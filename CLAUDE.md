# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project

Arogya Cafe backend — Spring Boot 3.3.4 on Java 21, PostgreSQL 16, Maven. Group `com.arogya.cafe`.

## Common commands

```bash
# DB (Postgres 16 on host port 5434, db=arogya_cafe, user/pass=arogya)
docker compose up -d
docker compose down

# Run app (uses local Postgres on 5434)
./mvnw spring-boot:run

# Build / test
./mvnw clean verify
./mvnw test
./mvnw -Dtest=MenuCatalogIT test                       # single test class
./mvnw -Dtest=MenuCatalogIT#duplicateCategoryNameReturns409 test  # single method
```

Integration tests spin up their **own** Testcontainers Postgres — they do not need `docker compose up` and do not touch the dev DB on 5434.

## Architecture

### Schema is owned by Flyway, not Hibernate
`spring.jpa.hibernate.ddl-auto=validate`. All schema changes go through new `V*__*.sql` files in `src/main/resources/db/migration/`. Never let Hibernate generate or alter tables. The canonical schema spec lives in [docs/DOMAIN_MODEL.md](docs/DOMAIN_MODEL.md) — when something is ambiguous, that doc is the source of truth (re-read it before adding entities or migrations).

Current migrations: V1 categories+menu_items, V2 seed catalog, V3 users (single `role` column, not a join table), V4 stock tracking + `stock_movements`, V5 `order_number_seq` + orders/order_items/payments.

### Layering (`com.arogya.cafe.*`)
`controller → service → repository → entity`, with `dto` (records) at the API boundary and `mapper` (MapStruct, `componentModel=spring` via compiler arg) between DTOs and entities. Constructor injection only — no field `@Autowired`. Controllers stay thin; transactional boundaries live on `@Service` classes.

### Two rules that are easy to break

1. **`stockQuantity` is never accepted from clients.** `MenuItemRequest` has no such field, and `MenuItemMapper` explicitly `@Mapping(target = "stockQuantity", ignore = true)` on both `toEntity` and `updateEntity`. Stock only changes via the payment/refund flow (see `DOMAIN_MODEL.md` §"Stock decrement on payment, not placement") and every change must write a `StockMovement` row in the same transaction.

2. **`OrderItem` snapshots `item_name` and `unit_price` at order time.** Historical orders must remain immutable against later menu edits — read from the snapshot columns, never re-resolve via `MenuItem`.

### Money & tax
All monetary fields are `NUMERIC(10,2)` / `BigDecimal`, never `double`. Tax = `round(subtotal × 0.05, 2)`, computed server-side and frozen onto the order at placement time. Never trust totals from the client.

### Order state machine
`PLACED → ACCEPTED → PREPARING → READY → SERVED`, with `CANCELLED` reachable only from `PLACED/ACCEPTED/PREPARING`. `READY` can only go to `SERVED`. `SERVED` and `CANCELLED` are terminal.

### Errors
Throw `ResourceNotFoundException` (→ 404) or `DuplicateResourceException` (→ 409). `GlobalExceptionHandler` also maps `MethodArgumentNotValidException` → 400 and `DataIntegrityViolationException` → 409, all with the `ApiError` record shape.

### Security
`SecurityConfig` currently permits all requests — JWT/auth wiring is planned but not in place. Don't assume `Authentication` is populated yet.

### Virtual threads
`spring.threads.virtual.enabled=true`. Avoid `synchronized` on hot paths — prefer `ReentrantLock`.
