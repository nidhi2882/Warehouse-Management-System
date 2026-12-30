# AGENTS.md

Instructions for AI coding agents working on StoreSync WMS. Read this file and `PHASE1_IMPLEMENTATION_PLAN.md` before changing anything. If the two disagree with a request, say so and ask before proceeding.

## Project

Multi-warehouse management system, a 3rd-year student project. Phase 1 is the minimum complete system (inbound, outbound, transfer, tasks, owner dashboard). Do not build Phase 2 or 3 features unless asked.

Stack: Java 21, Spring Boot 4.2, Spring Security 7, Spring Data JPA (Hibernate), PostgreSQL 16 (Docker), Flyway, Maven, Lombok. Base package `com.storesync`. App port 8085.

## Commands

```bash
docker compose up -d                 # start PostgreSQL
docker compose down -v               # wipe the database (dev only)
./mvnw spring-boot:run               # run the app
./mvnw test                          # run tests
docker exec -it wms-postgres psql -U wms_user -d wms_db -P pager=off
```

## Workflow for every task

1. Identify the checkpoint (CP0 to CP9) the task belongs to. Do not start work from a later checkpoint.
2. Read the existing code in the affected module before writing new code.
3. Make the smallest change that completes the task. No unrelated refactoring.
4. Write or update tests for business rules (status transitions, stock changes, permissions).
5. Run `./mvnw test` and fix failures before reporting done.
6. Report: what changed, files touched, how to verify, and anything left undone.

## Hard rules

### Inventory
- Only `InventoryService` may write to the `inventory` table. No other class may call an inventory repository's save, update or delete methods.
- Every inventory change must append a `stock_movement` row in the same transaction.
- Available = `on_hand - reserved`. Compute it; never store it.
- Sellable stock counts only `storage_locations.type = 'STORAGE'`. `RECEIVING` and `IN_TRANSIT` are not available.
- `reserve()` must be safe under concurrency (pessimistic lock or atomic conditional update). Never read-then-write without a lock.
- Never let stock go negative. The DB has CHECK constraints as a backstop; the code must still validate and throw `InsufficientStockException`.

### Database
- Schema changes only through new Flyway files `src/main/resources/db/migration/V<next>__<name>.sql` (double underscore).
- Never edit or delete an applied migration (V1 to V6 are applied).
- Keep `spring.jpa.hibernate.ddl-auto=validate`. Never use `update` or `create`.
- Seed or demo data goes in a `CommandLineRunner` or `db/seed`, never in versioned migrations.
- The users table is `users` (`user` is reserved).
- `tasks.reference_type` and `reference_id` are a logical link, not a foreign key. Values: `GRN_LINE`, `ORDER_ALLOCATION`, `TRANSFER_ITEM`.

### Architecture
- Modular monolith. Package per module under `com.storesync` (see the plan). A module may call another module's service interface, never its repository or entity internals.
- Layers: controller (HTTP, validation, DTOs) calls service (business rules, transactions) calls repository.
- Controllers never contain business logic and never return JPA entities. Use request and response DTOs (records).
- Constructor injection only. Use `@RequiredArgsConstructor`; no field `@Autowired`.
- Mark data-changing service methods `@Transactional`. Use `@Transactional(readOnly = true)` for queries.
- `spring.jpa.open-in-view` stays `false`. Use `FetchType.LAZY` and fetch what you need in the service.

### Security
- Passwords are stored as BCrypt hashes in `password_hash`. Never log passwords, hashes or JWTs.
- Every endpoint is authenticated except `/api/auth/**` and `/actuator/health`.
- Role check with `@PreAuthorize`. Warehouse check with `WarehouseScopeService.assertAccess(...)` for every request that touches a warehouse. OWNER bypasses the warehouse check.
- A worker may be assigned a task only if the worker belongs to the task's warehouse.
- Security failures use the same `ApiResponse` JSON (custom entry point and access-denied handler).

### API and errors
- Return `ApiResponse<T>` from every controller method. Use `ApiResponse.ok(data)`.
- Throw `ResourceNotFoundException`, `BusinessRuleException`, `InsufficientStockException` or another `AppException` subclass. Do not catch exceptions just to return error strings. `GlobalExceptionHandler` converts them.
- Validate input with Jakarta Validation (`@Valid`, `@NotNull`, `@Positive`, ...).
- Status values are Java enums stored with `@Enumerated(EnumType.STRING)`. Each lifecycle has one transition-validation method, for example `PurchaseOrderStatus.assertCanMoveTo(next)`. Do not scatter status checks.

### Code style
- Java 21 features welcome (records for DTOs, switch expressions).
- Logging with SLF4J (`@Slf4j`). `info` for state changes and stock operations, `warn` for rejected business operations, `error` only for unexpected failures with the exception as the last argument.
- JVM timezone is set to `Asia/Kolkata` in the main class; Hibernate stores timestamps in UTC. Use `OffsetDateTime` or `Instant` for timestamps, never `Date`.
- No comments restating the code. Comment only the why of non-obvious rules.
- Names: classes `PascalCase`, tables `snake_case` plural, columns `snake_case`.

## Business logic reference

### Inbound
PO `DRAFT -> SENT -> PARTIALLY_RECEIVED -> RECEIVED -> CLOSED`. A GRN is created per delivery against a `SENT` or `PARTIALLY_RECEIVED` PO. Line rule: `received = accepted + damaged`. Confirming a GRN receives accepted quantity into the warehouse's `RECEIVING` location, updates `po_items.received_qty` and the PO status, and creates putaway tasks. Completing a putaway task moves stock `RECEIVING -> bin`; only then is it available.

### Outbound
Order carries `origin_warehouse_id`. The allocation engine proposes allocations (no reservation): origin full, then same-city single warehouse with most stock, then split across origin and same-city warehouses, otherwise `NEEDS_MANUAL`. Sales Manager approval reserves stock. Pick tasks are created per allocation. Short pick releases the unpicked reservation and flags the order. Ready to ship creates one `shipments` row per fulfilling warehouse. Handover calls `deduct()`. Cancel before shipping releases reservations. Shipping itself is out of scope.

### Transfer
Request (destination manager or Owner), approve (source manager, reserves), pick task, dispatch (`move` source bin to the source's `IN_TRANSIT` location), receive (`move` from `IN_TRANSIT` to the destination `RECEIVING`; record received and damaged on `transfer_items`), putaway, available. No cancel after dispatch. Total company stock must be unchanged by a transfer.

### Warehouse creation
Creating a warehouse also inserts a `RECEIVING` location (code `RCV`) and an `IN_TRANSIT` location (code `TRN`). Inbound and transfer flows depend on them.

## Do not

- Do not write to `inventory` outside `InventoryService`.
- Do not edit applied migrations or enable Hibernate schema generation.
- Do not return entities from controllers or expose `password_hash`.
- Do not add libraries, frameworks, message queues, caches or microservices without asking. Those are Phase 3.
- Do not add features outside the current checkpoint.
- Do not commit `.env`, `logs/`, `target/` or secrets.
- Do not delete tests to make a build pass.

## Definition of done

- Compiles and `./mvnw test` passes.
- Business rules for the change have tests, including at least one failure case (wrong role, wrong warehouse, invalid transition, insufficient stock).
- Any schema change is a new Flyway migration that applies cleanly on a fresh database (`docker compose down -v` then start).
- Responses use `ApiResponse` and correct HTTP codes.
- Stock-changing code produces `stock_movement` rows.
- A short note of what changed and how to verify it.

## When unsure

Ask a clarifying question instead of guessing when the request touches stock accounting, permissions, or status transitions. Prefer the plan's definitions. If the plan is silent, choose the simplest design that satisfies Phase 1 and state the assumption.
