# Cafe Backend — Domain Model

## Conventions

- **Money**: `NUMERIC(10,2)`, non-negative. Currency is implicit (single-currency system).
- **Tax**: `tax = round(subtotal * 0.05, 2)`. Computed, never user-supplied.
- **Timestamps**: `TIMESTAMPTZ`, UTC. All entities have `created_at`; mutable entities have `updated_at`.
- **IDs**: `BIGINT` surrogate primary keys unless noted.
- **Soft constraints** (business rules) are enforced in the service layer; **hard constraints** (FKs, NOT NULL, CHECKs) live in the schema.

---

## Entities

### Category
Groups menu items (e.g. "Coffee", "Pastries").

| Column      | Type         | Notes                     |
|-------------|--------------|---------------------------|
| id          | BIGINT PK    |                           |
| name        | VARCHAR(80)  | UNIQUE, NOT NULL          |
| sort_order  | INT          | display ordering          |
| active      | BOOLEAN      | default TRUE              |
| created_at  | TIMESTAMPTZ  |                           |

### MenuItem
A sellable product.

| Column                | Type            | Notes                                          |
|-----------------------|-----------------|------------------------------------------------|
| id                    | BIGINT PK       |                                                |
| category_id           | BIGINT FK       | → Category.id                                  |
| name                  | VARCHAR(120)    | NOT NULL                                       |
| description           | TEXT            |                                                |
| price                 | NUMERIC(10,2)   | CHECK >= 0                                     |
| track_stock           | BOOLEAN         | default FALSE; if FALSE, ignore stock columns  |
| stock_quantity        | INT             | CHECK >= 0; only meaningful when track_stock   |
| low_stock_threshold   | INT             | alert when stock_quantity <= threshold         |
| available             | BOOLEAN         | manual on/off switch independent of stock      |
| created_at/updated_at | TIMESTAMPTZ     |                                                |

**Availability rule**: an item is orderable iff `available = TRUE` AND (`track_stock = FALSE` OR `stock_quantity > 0`).

### Role
Enum: `CUSTOMER`, `STAFF`, `ADMIN`.

- **CUSTOMER**: place orders, view own orders/payments.
- **STAFF**: transition order states, view all active orders.
- **ADMIN**: manage menu, categories, users, stock adjustments.

### User

| Column        | Type          | Notes                       |
|---------------|---------------|-----------------------------|
| id            | BIGINT PK     |                             |
| email         | VARCHAR(255)  | UNIQUE, NOT NULL            |
| password_hash | VARCHAR(255)  | NOT NULL                    |
| display_name  | VARCHAR(120)  |                             |
| role          | ENUM(Role)    | NOT NULL, default CUSTOMER  |
| active        | BOOLEAN       | default TRUE                |
| created_at    | TIMESTAMPTZ   |                             |

### Order

| Column        | Type           | Notes                                                  |
|---------------|----------------|--------------------------------------------------------|
| id            | BIGINT PK      |                                                        |
| customer_id   | BIGINT FK      | → User.id (role = CUSTOMER)                            |
| status        | ENUM(OrderStatus) | see state machine below                             |
| subtotal      | NUMERIC(10,2)  | sum of line totals                                     |
| tax           | NUMERIC(10,2)  | = round(subtotal * 0.05, 2)                            |
| total         | NUMERIC(10,2)  | = subtotal + tax                                       |
| placed_at     | TIMESTAMPTZ    |                                                        |
| accepted_at   | TIMESTAMPTZ    | nullable, set on transition                            |
| ready_at      | TIMESTAMPTZ    | nullable                                               |
| served_at     | TIMESTAMPTZ    | nullable                                               |
| cancelled_at  | TIMESTAMPTZ    | nullable                                               |
| cancel_reason | VARCHAR(255)   | nullable                                               |

**State machine**:

```
PLACED ──► ACCEPTED ──► PREPARING ──► READY ──► SERVED
   │           │             │           │
   └───────────┴─────────────┴───────────┴──► CANCELLED
```

- Forward transitions are linear and one-way; no skipping (except into CANCELLED).
- `CANCELLED` is terminal and only reachable from `PLACED`, `ACCEPTED`, or `PREPARING`. Once `READY`, the order can only go to `SERVED`.
- `SERVED` is terminal.
- Only STAFF/ADMIN may advance state. Customers may cancel only while `PLACED` and unpaid.

### OrderItem
A line on an order. **Snapshots** product fields so historical orders are immutable against menu edits.

| Column            | Type           | Notes                                  |
|-------------------|----------------|----------------------------------------|
| id                | BIGINT PK      |                                        |
| order_id          | BIGINT FK      | → Order.id, ON DELETE CASCADE          |
| menu_item_id      | BIGINT FK      | → MenuItem.id (reference only)         |
| item_name_snapshot| VARCHAR(120)   | NOT NULL — copied at order time        |
| unit_price_snapshot | NUMERIC(10,2) | NOT NULL — copied at order time       |
| quantity          | INT            | CHECK > 0                              |
| line_total        | NUMERIC(10,2)  | = unit_price_snapshot * quantity       |

**Snapshot rule**: `item_name_snapshot` and `unit_price_snapshot` are written once on order placement and never updated, even if the underlying `MenuItem` is renamed, repriced, or deleted. Receipts and historical reports read from snapshots, never from the live `MenuItem`.

### Payment

| Column         | Type            | Notes                                   |
|----------------|-----------------|-----------------------------------------|
| id             | BIGINT PK       |                                         |
| order_id       | BIGINT FK       | → Order.id, UNIQUE (one payment/order)  |
| amount         | NUMERIC(10,2)   | = Order.total                           |
| method         | ENUM            | CASH, CARD, WALLET                      |
| status         | ENUM            | PENDING, SUCCESS, FAILED, REFUNDED      |
| provider_ref   | VARCHAR(120)    | external gateway reference              |
| paid_at        | TIMESTAMPTZ     | set when status → SUCCESS               |
| created_at     | TIMESTAMPTZ     |                                         |

### StockMovement
Append-only audit log of every change to `MenuItem.stock_quantity`.

| Column        | Type          | Notes                                                |
|---------------|---------------|------------------------------------------------------|
| id            | BIGINT PK     |                                                      |
| menu_item_id  | BIGINT FK     | → MenuItem.id                                        |
| delta         | INT           | signed; negative = decrement, positive = restock     |
| reason        | ENUM          | SALE, RESTOCK, ADJUSTMENT, REFUND, WASTE             |
| order_id      | BIGINT FK     | nullable; set when reason = SALE / REFUND            |
| actor_user_id | BIGINT FK     | nullable; who triggered the change                   |
| note          | VARCHAR(255)  |                                                      |
| created_at    | TIMESTAMPTZ   |                                                      |

---

## Cross-cutting rules

### Stock decrement on payment, not placement
1. `POST /orders` creates `Order` (status `PLACED`) and `OrderItem` rows with snapshots. **No stock change.** Availability is checked but not reserved.
2. `POST /payments` for that order is attempted. On `Payment.status = SUCCESS`:
   - For each `OrderItem` where the linked `MenuItem.track_stock = TRUE`:
     - Decrement `stock_quantity` by `quantity` inside the same DB transaction as the payment update.
     - Insert a `StockMovement` row with `delta = -quantity`, `reason = SALE`, `order_id`, `actor_user_id`.
   - If any decrement would drive stock below 0, the entire payment transaction rolls back and `Payment.status` is set to `FAILED` with a stock-conflict error. The order remains `PLACED` and may be amended or cancelled.
3. Cancellation of an already-paid order issues a refund: `Payment.status → REFUNDED` and a compensating `StockMovement` (positive `delta`, `reason = REFUND`) per line. Unpaid cancellations touch no stock.

### Every stock change writes a StockMovement
- All writes to `MenuItem.stock_quantity` go through a single service method that emits the corresponding `StockMovement` in the same transaction.
- Manual admin adjustments use `reason = ADJUSTMENT` with a required `note`.
- Restocks use `reason = RESTOCK`.
- The current `stock_quantity` must always equal the sum of `StockMovement.delta` for that item (invariant, verifiable by reconciliation job).

### Money & tax
- All monetary fields are `NUMERIC(10,2)`; never `FLOAT`/`DOUBLE`.
- `Order.subtotal`, `tax`, `total` are recomputed server-side from `OrderItem.line_total` on every mutation prior to `PLACED` finalization; never trusted from the client.
- Tax rate (`0.05`) is a single configuration constant. Changes are forward-only — historical orders retain the tax that was computed at placement time.

---

## Entity relationships

```
Category 1──* MenuItem 1──* OrderItem *──1 Order *──1 User(customer)
                 │                            │
                 │                            1
                 │                            │
                 │                          Payment
                 │
                 1
                 │
                 *
            StockMovement *──? Order
                          *──? User(actor)
```
