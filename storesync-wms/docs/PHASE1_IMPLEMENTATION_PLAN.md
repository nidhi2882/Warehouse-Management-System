# StoreSync WMS: Phase 1 Implementation Plan

Audience: the 3rd-year project team and AI coding agents. Read `AGENTS.md` for the coding rules; this file is the roadmap and the source of truth for business flows.

## 1. Project summary

StoreSync is a multi-warehouse management system. Phase 1 delivers the minimum complete warehouse system. Phase 2 adds features and automation. Phase 3 splits it into services and adds system-design concepts.

| Item | Value |
|---|---|
| Backend | Spring Boot 4.2, Java 21, Maven, Spring Security 7 |
| Database | PostgreSQL 16 in Docker, schema managed by Flyway |
| Base package | `com.storesync` |
| App port | 8085 (`server.port`) |
| DB port | 5432 or 5433 on the host (check `docker-compose.yml`) |
| Frontend | React (see `FRONTEND_DESIGN_PROMPT.md`) |
| Architecture | Modular monolith (so Phase 3 is a split, not a rewrite) |

## 2. Roles

| Role | Scope | Main duties |
|---|---|---|
| OWNER | All warehouses | Create warehouses and users, assign users to warehouses, monitor everything |
| WAREHOUSE_MANAGER | Assigned warehouses (one or many) | Purchase orders, GRN, damage, putaway tasks, adjustments, transfers |
| SALES_MANAGER | Assigned warehouses | Create/receive sales orders, review allocation, create pick tasks, mark ready to ship |
| WORKER | One warehouse | See assigned tasks, start and complete them, report short picks |

Warehouse access comes from the `user_warehouses` junction table. OWNER skips the scope check.

## 3. Status of work

| Checkpoint | Status |
|---|---|
| CP0 Foundation | Done except `.gitignore`, README, Postman collection |
| CP1 to CP9 | Not started |

Database: migrations V1 to V6 are applied (25 tables plus `flyway_schema_history`). Never edit an applied migration. New changes go in `V7__...sql` and onward.

## 4. Non-negotiable rules

1. Only `InventoryService` writes to `inventory`. Every change also appends a `stock_movement` row in the same transaction.
2. Available stock = `on_hand - reserved`. It is computed, never stored.
3. Stock is sellable only from locations of type `STORAGE`. `RECEIVING` and `IN_TRANSIT` stock is not available.
4. Each document type (PO, sales order, task, transfer, GRN, allocation) has a status enum and a single place that validates transitions.
5. Every service method that changes data is `@Transactional`.
6. Throw `AppException` subclasses. Never return null or error strings. The `GlobalExceptionHandler` formats the response.
7. Every endpoint returns `ApiResponse<T>`.
8. Every manager-level endpoint checks role and warehouse scope.
9. Modules talk to each other only through service interfaces, never through another module's repository.
10. Build and test the backend for a checkpoint before building its UI.

## 5. Module layout

```
com.storesync
 ├── common      (api, exception, security helpers, audit)
 ├── auth        (login, JWT)
 ├── user
 ├── warehouse   (warehouse, storage_location, user assignment)
 ├── product     (product, supplier, customer, reorder level)
 ├── inventory   (InventoryService, stock_movement, adjustments)
 ├── task        (generic task engine)
 ├── notification
 ├── procurement (purchase order, GRN, damage report)
 ├── order       (sales order, allocation, shipment)
 ├── transfer    (stock transfer)
 └── dashboard   (read-only reports)
```

## 6. Checkpoints

Each checkpoint lists what to build and a "Done when" test. Do not start the next checkpoint until the current one passes.

### CP0: Foundation
Build: repo structure, config, Flyway, logging, global exception handler, `ApiResponse`, health endpoint, `.gitignore`, README, Postman collection.
Done when: app boots, migrations apply, `/actuator/health` returns UP, errors return the standard JSON shape.

### CP1: Auth, roles, warehouse scope
Tables: `users`, `user_warehouses`, `audit_logs` (exist).
Build: `Role` enum, `User` entity with `@ManyToMany Set<Warehouse>`, BCrypt, `POST /api/auth/login` returning a JWT, JWT filter, `SecurityFilterChain`, custom 401 and 403 handlers writing `ApiResponse`, `@PreAuthorize` role guards, `WarehouseScopeService.assertAccess(userId, warehouseId)`, seeded Owner via `CommandLineRunner`, audit helper.
Done when: a WORKER gets 403 on manager endpoints; a manager gets 403 on another manager's warehouse; login works; `/actuator/health` and `/api/auth/**` are public.

### CP2: Master data
Tables: `warehouses`, `storage_locations`, `products`, `reorder_levels`, `suppliers`, `supplier_products`, `customers`.
Build: Owner CRUD for warehouses and users plus warehouse assignment. Creating a warehouse must also insert one `RECEIVING` location (code `RCV`) and one `IN_TRANSIT` location (code `TRN`). Manager CRUD for locations, products, suppliers, customers, reorder levels. City and state come from dropdowns. Latitude and longitude are optional and not shown in forms.
Done when: the Owner sets up two warehouses in different cities with bins, products and users.

### CP3: Inventory core
Tables: `inventory`, `stock_movement`.
Build `InventoryService` with: `receive`, `move`, `reserve`, `release`, `deduct`, `adjust(reason)`, plus queries for stock per warehouse and product, available quantity, and the low-stock list. Use pessimistic row locking (or atomic conditional UPDATE) for `reserve`.
Done when: 20 concurrent reservations for 10 units yield exactly 10 successes; every change appears in `stock_movement`; DB CHECK constraints never fire in normal flows.

### CP4: Task and notification engine
Tables: `tasks`, `notifications`.
Build: generic create, assign, start, complete, short-complete, cancel. A worker can be assigned only if they belong to the task's warehouse. Notification create, list unread, mark read. Task columns `priority`, `due_at`, `sequence_no`, `parent_task_id` exist but have no logic in Phase 1.
Done when: a manager creates a task, the worker sees a notification, completes it, and the manager sees the status change.

### CP5: Inbound
Tables: `purchase_orders`, `po_items`, `grn`, `grn_lines`, `damage_reports`.
Flow: low-stock list, then PO `DRAFT -> SENT`. GRN against a PO per delivery (partial deliveries allowed). `received = accepted + damaged`. On GRN confirm: call `InventoryService.receive()` for accepted quantity into the `RECEIVING` location, update `po_items.received_qty`, update PO status. Create putaway tasks. On putaway completion: `move()` from `RECEIVING` to the bin, and stock becomes available.
`grn_lines.damaged_qty` is the quantity source of truth; `damage_reports` holds reason, description, photo.
Done when: PO, then partial GRN with damage, then putaway, then available stock works, and the ledger shows every step.

### CP6: Outbound
Tables: `sales_orders`, `sales_order_items`, `order_allocations`, `shipments`.
Flow:
1. Sales order is created with `origin_warehouse_id` (the warehouse that received it). Sales Manager is notified.
2. Allocation engine (section 7) creates `PROPOSED` allocations.
3. Sales Manager reviews, may change warehouses, and approves. Approval calls `reserve()`. If reserve fails, show "stock changed, re-run allocation".
4. Pick tasks are created per allocation and assigned to workers of that warehouse.
5. Worker completes or reports a short pick (releases the unpicked reservation and flags the order).
6. Order goes `PICKING -> PACKED -> READY_TO_SHIP`. One `shipments` row per fulfilling warehouse is created (this is the shipment-agency notice; actual shipping is out of scope).
7. On handover, call `deduct()` and clear the reservation.
8. Cancellation before shipping releases reservations.
Done when: one order flows New to Shipped with correct stock at every step; short pick and cancellation both leave stock consistent.

### CP7: Stock transfer
Tables: `stock_transfers`, `transfer_items`.
Flow: destination manager (or Owner) requests; source manager approves (`reserve`); transfer pick task; on dispatch `move()` from the source bin to the source's `IN_TRANSIT` location; on arrival `move()` from that `IN_TRANSIT` location to the destination's `RECEIVING`; record `received_qty` and `damaged_qty` on `transfer_items`; putaway task; stock becomes available. Cancellation is not allowed after dispatch in Phase 1. Missing units become an `ADJUST` with a reason.
Done when: total company stock is unchanged across the transfer and the ledger shows both sides.

### CP8: Owner dashboard and reports
Build: stock by warehouse and product, low-stock items, pending POs, task counts by status, order pipeline, transfer status (including in-transit quantities), audit log viewer, per-product movement viewer.
Done when: the Owner sees the network state on one screen.

### CP9: Hardening and demo
Build: integration tests for the three flows plus the concurrency test, permission matrix tests, seed data for a realistic demo, Swagger/OpenAPI, README with architecture diagram, scripted demo scenario.
Done when: a teammate who did not build the system runs the demo from the README.

Minimum viable submission: CP0 to CP6. Safe cut order if time runs short: transfer polish, dashboard extras, packing details. Never cut CP3 or the three core flows.

## 7. Allocation algorithm (Phase 1)

For each order line, stop at the first rule that works.

1. Origin warehouse can cover the full quantity: allocate there.
2. Another active warehouse in the same city as the origin can cover the full quantity: pick the one with the most available stock (tie-break by lowest warehouse id).
3. Split across the origin and same-city warehouses (origin first, then highest stock first), one allocation row per warehouse.
4. Otherwise delete partial proposals for that line, set the line `NEEDS_MANUAL`, set the order `NEEDS_REVIEW`, notify the Sales Manager.

Rules: availability counts only `STORAGE` locations; skip inactive warehouses; proposals do not reserve; re-running allocation deletes old `PROPOSED` rows and recomputes. Distance-based and same-state fallback are Phase 2.

## 8. Status lifecycles

| Entity | Statuses |
|---|---|
| Purchase order | DRAFT, SENT, PARTIALLY_RECEIVED, RECEIVED, CLOSED, CANCELLED |
| GRN | DRAFT, CONFIRMED, CANCELLED |
| Sales order | NEW, NEEDS_REVIEW, PROPOSED, APPROVED, PICKING, PACKED, READY_TO_SHIP, SHIPPED, CANCELLED |
| Order allocation | PROPOSED, APPROVED, PICKED, SHIPPED, CANCELLED |
| Shipment | READY_TO_SHIP, HANDED_OVER, CANCELLED |
| Task | ASSIGNED, IN_PROGRESS, COMPLETED, SHORT, CANCELLED |
| Transfer | REQUESTED, APPROVED, PICKING, IN_TRANSIT, RECEIVED, CLOSED, CANCELLED |

Task types: `PUTAWAY`, `PICK`, `TRANSFER_PICK`. `tasks.reference_type` values: `GRN_LINE`, `ORDER_ALLOCATION`, `TRANSFER_ITEM` (logical link, not a foreign key).

## 9. Stock movement types

`RECEIVE`, `PUTAWAY`, `RESERVE`, `RELEASE`, `PICK`, `DEDUCT`, `ADJUST`, `TRANSFER_OUT`, `TRANSFER_IN`. Manual adjustments use `ADJUST` with a `reason` (DAMAGE, LOSS, COUNT_CORRECTION, FOUND, OTHER).

## 10. API conventions

- Base path `/api`. JSON only.
- Success: `{ "success": true, "message": "...", "data": {...}, "timestamp": "..." }`
- Error: `{ "success": false, "errorCode": "...", "message": "...", "errors": {field: msg}, "timestamp": "..." }`

| Case | HTTP | errorCode |
|---|---|---|
| Validation failure | 400 | VALIDATION_ERROR |
| Malformed request | 400 | BAD_REQUEST |
| Not authenticated | 401 | UNAUTHORIZED |
| Wrong role or warehouse | 403 | FORBIDDEN |
| Not found | 404 | NOT_FOUND |
| Insufficient stock, duplicate, concurrent edit | 409 | INSUFFICIENT_STOCK, DATA_CONFLICT, CONCURRENT_UPDATE |
| Invalid transition or business rule | 422 | BUSINESS_RULE_VIOLATION |
| Unexpected | 500 | INTERNAL_ERROR |

## 11. Environment notes

- JVM timezone is set to `Asia/Kolkata` in the main class (logs show IST; fixes the `Asia/Calcutta` connection error). Hibernate writes timestamps in UTC (`hibernate.jdbc.time_zone=UTC`).
- `ddl-auto: validate`. Flyway owns the schema.
- Spring Boot run from the IDE or Maven does not read `.env`. Defaults in `application.yml` must match `.env`.
- Local PostgreSQL on Windows can occupy port 5432; use `5433:5432` in compose if so.
- The table is `users`, because `user` is reserved in PostgreSQL.

## 12. Phase 2 and 3 backlog (do not build now)

Phase 2: auto-generated POs, task priority/SLA/pick-path sequencing/batch picking/auto-assignment/escalation, split shipments polish, cycle counts, returns, batch/expiry, email/SMS, geocoding and distance-based allocation, adjustment approval workflow, reports.
Phase 3: service split (inventory, orders, procurement, notification), message queue and events, caching, concurrency and scaling.

Anything not listed in a Phase 1 checkpoint goes to this backlog, not into the code.
