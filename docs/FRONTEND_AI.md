# Frontend AI Handoff — Arogya Cafe Backend

You are building a frontend that talks to the Arogya Cafe REST + WebSocket backend. This file is the contract. Read it once before writing any client code.

---

## 1. Connection

| | Value |
|---|---|
| Base URL (dev) | `http://localhost:8080` |
| API prefix | `/api/v1` |
| OpenAPI spec | `GET /v3/api-docs` (JSON) |
| Swagger UI | `GET /swagger-ui/index.html` |
| WebSocket (STOMP) | `ws://localhost:8080/ws` |
| Health | `GET /actuator/health` (public) |

**Treat `/v3/api-docs` as the source of truth.** If anything in this doc disagrees with the live spec, the spec wins. You can generate a typed client (openapi-typescript, openapi-generator, etc.) directly from it.

CORS is configured via `app.cors.allowed-origins` on the backend; if you get blocked, ask backend to add your origin.

---

## 2. Authentication

JWT, HS256, sent as `Authorization: Bearer <token>`.

### Roles

| Role | Capabilities |
|---|---|
| `CUSTOMER` | Place orders; view + pay for own orders |
| `STAFF` | Everything CUSTOMER can do + kitchen + inventory |
| `ADMIN` | Everything STAFF can do + menu/category mutations |

### Endpoints (public — no token required)

```
POST /api/v1/auth/register
  body: { email, password (≥8 chars), displayName? }
  201 → AuthResponse                      // newly registered users are CUSTOMER
  409 if email already exists

POST /api/v1/auth/login
  body: { email, password }
  200 → AuthResponse
  401 on bad credentials / disabled account
```

### `AuthResponse`

```ts
{
  token: string;            // JWT — store securely (httpOnly cookie preferred; localStorage acceptable for dev)
  tokenType: "Bearer";
  expiresInSeconds: number; // re-login before this elapses
  userId: number;
  email: string;
  displayName: string | null;
  role: "CUSTOMER" | "STAFF" | "ADMIN";
}
```

### Seeded admin (dev only)

```
email:    admin@arogya-cafe.local
password: admin123
```

### What to do on 401 / 403

- **401**: token missing, malformed, expired, or wrong credentials → clear stored token, send user to login.
- **403**: token is valid but role insufficient → show "not allowed" UI; do NOT log the user out.

---

## 3. Error envelope

Every 4xx/5xx response (including those produced by Spring Security) has this shape:

```ts
type ApiError = {
  timestamp: string;        // ISO-8601
  status: number;           // HTTP status
  error: string;            // e.g. "Conflict"
  message: string;          // human-readable
  path: string;             // request URI
  violations: Array<{ field: string; message: string }>;  // [] except on 400 validation
};
```

Show `message` to users; iterate `violations` to highlight invalid form fields on 400.

---

## 4. Endpoint catalog

All paths below are under `/api/v1`. **Auth column**: 🌐 public, 🔒 any logged-in user, 👤 CUSTOMER owns it, 👨‍🍳 STAFF or ADMIN, 👑 ADMIN only.

### Catalog (browse menu)

| Method | Path | Auth | Notes |
|---|---|---|---|
| GET | `/categories` | 🌐 | paged |
| GET | `/categories/{id}` | 🌐 | |
| POST | `/categories` | 👑 | 409 on duplicate name |
| PUT | `/categories/{id}` | 👑 | |
| DELETE | `/categories/{id}` | 👑 | 204 |
| GET | `/menu-items?categoryId=&search=&available=&page=&size=` | 🌐 | paged; `search` matches name/description case-insensitive |
| GET | `/menu-items/{id}` | 🌐 | |
| POST | `/menu-items` | 👑 | `stockQuantity` in body is **silently ignored** |
| PUT | `/menu-items/{id}` | 👑 | `stockQuantity` ignored |
| DELETE | `/menu-items/{id}` | 👑 | 204 |

### Orders & payments

| Method | Path | Auth | Notes |
|---|---|---|---|
| POST | `/orders` | 🔒 | snapshots prices; computes subtotal/tax/total server-side |
| GET | `/orders/mine` | 🔒 | paged, newest first |
| GET | `/orders/{id}` | 👤/👨‍🍳 | customers must own it; staff/admin can read any |
| POST | `/orders/{id}/payments` | 👨‍🍳 | one payment per order; on SUCCESS, stock is decremented atomically |

### Inventory (STAFF/ADMIN)

| Method | Path | Notes |
|---|---|---|
| POST | `/inventory/{id}/restock` | positive `quantity`; reason RESTOCK |
| POST | `/inventory/{id}/adjust` | signed `delta`; `note` is required |
| GET | `/inventory/movements?itemId=&reason=&from=&to=&page=&size=` | paged; ISO-8601 instants |
| GET | `/inventory/low-stock` | items where `trackStock=true` AND `stockQuantity ≤ lowStockThreshold` |

### Kitchen (STAFF/ADMIN)

| Method | Path | Effect |
|---|---|---|
| GET | `/kitchen/queue` | active orders (PLACED/ACCEPTED/PREPARING/READY), oldest first |
| POST | `/kitchen/orders/{id}/accept` | → ACCEPTED |
| POST | `/kitchen/orders/{id}/start` | → PREPARING |
| POST | `/kitchen/orders/{id}/ready` | → READY |
| POST | `/kitchen/orders/{id}/serve` | → SERVED (terminal) |

Illegal transitions (e.g. PLACED → READY) return **409**.

---

## 5. Key request / response shapes

These are the shapes you will use most. Full schemas live in `/v3/api-docs`.

### Place order

```ts
// POST /api/v1/orders
type CreateOrderRequest = {
  items: Array<{ menuItemId: number; quantity: number /* > 0 */ }>;
};
```

### Order

```ts
type Order = {
  id: number;
  orderNumber: number;        // human-friendly counter (starts at 1000)
  customerId: number;
  status: "PLACED" | "ACCEPTED" | "PREPARING" | "READY" | "SERVED" | "CANCELLED";
  subtotal: string;           // BigDecimal serialized as string-or-number; treat as decimal
  tax: string;                // = subtotal × 0.05, rounded HALF_UP to 2 dp
  total: string;              // = subtotal + tax
  placedAt: string;           // ISO-8601 instant
  acceptedAt: string | null;
  readyAt: string | null;
  servedAt: string | null;
  cancelledAt: string | null;
  cancelReason: string | null;
  items: Array<{
    id: number;
    menuItemId: number;
    itemName: string;         // SNAPSHOT — frozen at order time
    unitPrice: string;        // SNAPSHOT — frozen at order time
    quantity: number;
    lineTotal: string;
  }>;
};
```

**Important**: always render `itemName` and `unitPrice` from the order's `items[].*Snapshot` fields. Do NOT fetch the live `MenuItem` to display old orders — the menu may have been renamed or repriced since.

### Pay an order

```ts
// POST /api/v1/orders/{id}/payments
type PaymentRequest = {
  method: "CASH" | "CARD" | "WALLET";
  providerRef?: string;
};

type Payment = {
  id: number;
  orderId: number;
  amount: string;                   // = order.total
  method: "CASH" | "CARD" | "WALLET";
  status: "PENDING" | "SUCCESS" | "FAILED" | "REFUNDED";
  providerRef: string | null;
  paidAt: string | null;
  createdAt: string;
};
```

**409 on payment** means insufficient stock — show "Item ran out, please review your order" and refresh stock.

### Menu item (response)

```ts
type MenuItem = {
  id: number;
  categoryId: number;
  categoryName: string;
  name: string;
  description: string | null;
  price: string;                    // BigDecimal
  available: boolean;
  trackStock: boolean;
  stockQuantity: number;            // read-only over HTTP
  lowStockThreshold: number;
  createdAt: string;
  updatedAt: string;
};
```

### Paged responses

Spring Data `Page<T>` shape (all list endpoints that say "paged"):

```ts
type Page<T> = {
  content: T[];
  number: number;        // page index, 0-based
  size: number;
  totalElements: number;
  totalPages: number;
  first: boolean;
  last: boolean;
  empty: boolean;
};
```

Pass `?page=0&size=20&sort=fieldName,desc` on any paged endpoint.

---

## 6. WebSocket (STOMP)

Endpoint: `ws://localhost:8080/ws` (SockJS not enabled — use a plain STOMP client like `@stomp/stompjs`).

The server pushes to two topics after each order state change (fires **after** the DB commit succeeds):

| Topic | Audience | Subscribe when |
|---|---|---|
| `/topic/kitchen` | STAFF/ADMIN dashboards | staff is viewing the kitchen queue |
| `/topic/orders/{customerId}` | A specific customer | customer is on their orders page |

### Event payload

```ts
type OrderStateChangedEvent = {
  orderId: number;
  orderNumber: number;
  customerId: number;
  previousStatus: OrderStatus | null;   // null on placement (no previous)
  newStatus: OrderStatus;
  occurredAt: string;
};
```

### Recommended client wiring

```ts
// pseudo-code, @stomp/stompjs
const client = new Client({
  brokerURL: "ws://localhost:8080/ws",
  connectHeaders: { Authorization: `Bearer ${token}` }, // optional today (broker is permissive in dev)
});
client.onConnect = () => {
  if (user.role === "CUSTOMER") {
    client.subscribe(`/topic/orders/${user.userId}`, (msg) =>
      toast(`Order #${JSON.parse(msg.body).orderNumber} is now ${JSON.parse(msg.body).newStatus}`)
    );
  } else {
    client.subscribe("/topic/kitchen", (msg) => refreshQueue(JSON.parse(msg.body)));
  }
};
client.activate();
```

After WS-driven UI updates, you can still trust the REST GET — both go through the same transactional event listener, so the WS push lags the DB commit by single-digit ms at most.

---

## 7. Money

All money fields are server-formatted **two-decimal** values. Treat them as strings end-to-end (e.g. `"150.00"`) and parse only at the display boundary with a decimal library (`decimal.js`, `dinero.js`). Never do client-side `Number(price) * qty` for totals you're going to send back — the server recomputes anyway and will reject mismatches.

Tax rate is hard-coded at **5%** server-side (`tax = round(subtotal × 0.05, 2)`, total = subtotal + tax). Show this in the UI but never compute and submit it.

---

## 8. Order lifecycle UI guide

```
PLACED ──► ACCEPTED ──► PREPARING ──► READY ──► SERVED
   │           │             │           │
   └───────────┴─────────────┴───────────┴──► CANCELLED
```

- Customer view of an order: poll `/orders/{id}` on mount + subscribe to `/topic/orders/{userId}` for updates.
- Pay button is enabled only when `status === "PLACED"` and no `Payment` exists yet (the API enforces this; UI should mirror).
- Once `status === "READY"`, the order can only go to `SERVED` — no cancel button.
- `SERVED` and `CANCELLED` are terminal; render them as a finalized receipt view.

---

## 9. Quickstart curl

```bash
# 1. Log in as the seeded admin
TOKEN=$(curl -s -X POST http://localhost:8080/api/v1/auth/login \
  -H "Content-Type: application/json" \
  -d '{"email":"admin@arogya-cafe.local","password":"admin123"}' \
  | jq -r .token)

# 2. Browse menu (public)
curl -s "http://localhost:8080/api/v1/menu-items?size=5" | jq

# 3. Register a customer
curl -s -X POST http://localhost:8080/api/v1/auth/register \
  -H "Content-Type: application/json" \
  -d '{"email":"alice@test.local","password":"secret12345","displayName":"Alice"}'

# 4. Place an order as that customer
CTOK=$(curl -s -X POST http://localhost:8080/api/v1/auth/login \
  -H "Content-Type: application/json" \
  -d '{"email":"alice@test.local","password":"secret12345"}' | jq -r .token)

curl -s -X POST http://localhost:8080/api/v1/orders \
  -H "Authorization: Bearer $CTOK" \
  -H "Content-Type: application/json" \
  -d '{"items":[{"menuItemId":1,"quantity":2}]}'

# 5. Take it through the kitchen as admin
curl -s -X POST http://localhost:8080/api/v1/kitchen/orders/1/accept -H "Authorization: Bearer $TOKEN"
curl -s -X POST http://localhost:8080/api/v1/kitchen/orders/1/start  -H "Authorization: Bearer $TOKEN"
curl -s -X POST http://localhost:8080/api/v1/kitchen/orders/1/ready  -H "Authorization: Bearer $TOKEN"
curl -s -X POST http://localhost:8080/api/v1/kitchen/orders/1/serve  -H "Authorization: Bearer $TOKEN"
```

---

## 10. Things you do NOT need to handle client-side

- Computing `subtotal`, `tax`, `total`, or `lineTotal` — backend does it.
- Setting `orderNumber` — backend does it (Postgres sequence).
- Decrementing stock — backend does it on payment success.
- Validating order-state transitions — backend rejects with 409 if illegal.
- Holding stock between order placement and payment — there is no reservation; treat stock as advisory until payment succeeds.

---

## 11. Open questions to surface to backend before building

- Rate limiting on `/auth/**` is planned but not yet wired — confirm behavior before adding client retry/backoff.
- WebSocket auth is currently permissive in dev — confirm how prod will authenticate STOMP connections before building auto-reconnect logic.
- No refresh-token endpoint exists yet — when the JWT expires, the user must log in again. Design your token expiry UX accordingly.
