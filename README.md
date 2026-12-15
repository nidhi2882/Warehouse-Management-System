# StoreSync

**A multi-warehouse management system (WMS) for businesses that sell through a website, retail shops and direct orders.**

StoreSync keeps stock accurate across warehouses in different cities. It sends each order to the nearest warehouse that has stock, splits it when needed, guides picking and dispatch, moves stock between warehouses and keeps customers informed.

> **Status:** in development. Sections marked *planned* describe the target design.

## Table of Contents

1. [Business Scenario](#1-business-scenario)
2. [Problems It Solves](#2-problems-it-solves)
3. [Features](#3-features)
4. [Roles and Permissions](#4-roles-and-permissions)
5. [Architecture](#5-architecture)
6. [Order Lifecycle and Allocation](#6-order-lifecycle-and-allocation)
7. [Inbound and Inventory Rules](#7-inbound-and-inventory-rules)
8. [Data Model](#8-data-model)
9. [API Overview](#9-api-overview)
10. [Events](#10-events)
11. [Consistency, Concurrency and Reliability](#11-consistency-concurrency-and-reliability)
12. [Security](#12-security)
13. [Configuration](#13-configuration)
14. [Tech Stack](#14-tech-stack)
15. [Project Structure](#15-project-structure)
16. [Getting Started](#16-getting-started)
17. [Testing](#17-testing)
18. [Demo Scenarios](#18-demo-scenarios)
19. [Scope and Limitations](#19-scope-and-limitations)
20. [Future Work](#20-future-work)

---

## 1. Business Scenario

A company has warehouses in several cities and receives orders from three channels:

| Channel | Source | Entered by | Typical order |
| --- | --- | --- | --- |
| E-commerce | Website, through an API | System | Few items |
| Shop | Retail shops | Sales Manager | Larger quantities, requested delivery date |
| Direct | Phone, email, sales representative | Sales Manager | Small or large |

The system is generic for any single business:

- It works with one warehouse or many. Every record carries a warehouse.
- Business values (alert days, lock limits, split policy) are settings, not code.
- Optional features, such as batch and expiry tracking, apply only to products that are flagged for them.

## 2. Problems It Solves

| Problem | How StoreSync handles it |
| --- | --- |
| Two orders take the last unit | Stock reservation with locking. Stock never goes negative |
| Which warehouse should ship | Nearest warehouse with enough stock, split across warehouses if needed |
| Stock in the system is wrong | Append-only movement history, approved adjustments, cycle counts |
| One warehouse runs low | Low stock alerts and stock transfers between warehouses |
| Goods expire on the shelf | Batch and expiry tracking, earliest-expiry-first picking, expiry alerts |
| The website sends the same order twice | Duplicate protection on source system and external order ID |
| Workers walk too far | Pick route ordered by location sequence |
| Work is unevenly shared | Tasks assigned to the worker with the least open work |
| Customers do not know the order status | Status history and email on dispatch and delivery |
| Nobody knows who changed stock | Audit trail with user and time for every change |

## 3. Features

### 3.1 Identity

- Register warehouses (code, name, address, latitude, longitude). Code is unique.
- Register users with one role and one warehouse. Email is unique and the password is stored encrypted.
- Login with email and password, receiving a JWT with role and warehouse. Inactive users are refused, and the account locks after repeated failures.
- Update roles and activate or deactivate users within one's own scope. Deactivation takes effect immediately.

### 3.2 Master Data

- **Products:** one catalogue shared by all warehouses. SKU, name, category, description, unit of measurement, reorder level, fast-moving flag, expiry-tracked flag.
- **Storage locations:** zone, row, shelf, bin, a pick sequence (lower means closer to dispatch) and a type (storage or staging).
- **Suppliers** and **customers** (type Online, Shop or Direct) with one or more delivery addresses, including coordinates.
- Master data is deactivated, never deleted, so history stays valid.

### 3.3 Goods Inbound

1. Create a **purchase order** for a supplier and warehouse.
2. **Receive goods** against the order, with accepted and damaged quantities. Partial receipts are allowed. Batch number and expiry date are required for expiry-tracked products.
3. The system **suggests a storage location**: fast-moving products near dispatch, near-expiry products in front locations. A manager can change it.
4. **Putaway tasks** are created and assigned to the worker with the least workload.
5. The worker confirms the stored quantity. Inventory and the movement history update in one transaction.

### 3.4 Inventory

- **View inventory** by warehouse, location, product and batch: on hand, reserved and available.
- **Stock movement history** for every receipt, putaway, reservation, pick, transfer and adjustment. It cannot be edited or deleted.
- **No negative stock:** any operation that would make stock negative is rejected.
- **Transfers** between locations or warehouses. Stock between warehouses shows as in transit until the destination confirms.
- **Adjustments** with a reason. A SuperAdmin approves before inventory changes.
- **Cycle counts:** count selected locations, review differences and raise adjustments.
- **Low stock** monitoring against the reorder level, and **expiry** monitoring for near-expiry and expired batches. Expired stock is never allocated.

### 3.5 Outbound

- **Order creation** by the Sales Manager, with channel, customer, delivery address and requested delivery date. Orders can be cancelled before packing.
- **E-commerce intake:** an API receives website orders and blocks duplicates.
- **Allocation and reservation** (see section 6).
- **Pick tasks** assigned by workload, with items listed in **route order**.
- **Picking** with quantity confirmation and short-pick reasons. **Packing** with package weight.
- **Shipment scheduling:** vehicle, driver, pickup time, carrier and tracking number. **Dispatch** and **delivery status** updates, with full status history.
- **Customer email** on dispatch and delivery, retried if sending fails.

### 3.6 Reports

| Report | Content |
| --- | --- |
| Inventory | Total, available and reserved stock by warehouse and product |
| Stock movement | Movement type, quantity, source, destination, user and date |
| Orders | Orders by status and date, with allocated warehouses and quantities |
| Warehouse performance | Average order processing time (allocation to dispatch) and picking accuracy (share of pick lines picked in full) |

## 4. Roles and Permissions

Each user has exactly one role and one warehouse. SuperAdmin can access all warehouses.

| Area | SuperAdmin | Warehouse Manager | Sales Manager | Warehouse Staff |
| --- | --- | --- | --- | --- |
| Warehouses | Create, edit | View own | View | View own |
| Users | Manage all | Manage own warehouse | None | None |
| Products | Create, edit | View | View | View |
| Storage locations | View all | Create, edit own | None | View own |
| Suppliers | Create, edit | Create, edit | View | View |
| Customers | Create, edit | View | Create, edit | None |
| Purchase orders | View | Create | None | View |
| Receiving and putaway | View | Create tasks | None | Perform |
| Inventory view and reports | All warehouses | Own warehouse | None | None |
| Transfers and cycle count | View | Create | None | Count |
| Adjustments | Approve | Request | None | None |
| Customer orders | View | View | Create, cancel | View |
| Picking and packing | View | Assign | None | Perform |
| Shipment and delivery | View | Schedule, dispatch, update | None | None |

Every request is checked against the user's role and warehouse.

## 5. Architecture

StoreSync uses a **hybrid architecture**: the transaction-heavy core is a modular monolith, with a few separate services around it that communicate through Kafka.

```mermaid
flowchart LR
    Client[Web and handheld clients] --> GW[API Gateway]
    Shop[E-commerce site] --> INT[Integration Service]
    GW --> CORE[StoreSync Core]
    GW --> ID[Identity Service]
    INT -- OrderReceived --> K[(Kafka)]
    K --> CORE
    CORE -- Outbox events --> K
    K --> NOT[Notification Service]
    K --> REP[Reporting Service]
    CORE --> DB[(Core PostgreSQL)]
    INT --> IDB[(Integration DB)]
    NOT --> NDB[(Notification DB)]
    REP --> RDB[(Reporting DB)]
```

### Components

| Component | Responsibility | Why it is separate (or not) |
| --- | --- | --- |
| **Core** | Master data, inbound, inventory, orders, fulfillment | Reservation, putaway and picking must succeed or fail together, so they share one database transaction |
| **Identity** | Users, login, tokens | A separate security boundary that every part depends on |
| **Integration** | E-commerce order intake, duplicate check | Absorbs traffic spikes and retries so the core is never hit directly |
| **Notification** | Customer emails with retry | An email failure must never block warehouse work |
| **Reporting** | Read models and reports | Heavy reads stay off the core database |
| **API Gateway** | Routing, token check | One entry point for clients |

### Core modules

`identity` · `master` · `inbound` · `inventory` · `sales` · `fulfillment` · `common`

Modules call each other through interfaces and never read another module's tables directly, so any module can be extracted into a service later.

### Build approach

The core is built first as a working monolith. Kafka and the surrounding services are added after the core flow works, and each service is extracted only when there is a reason to separate it.

## 6. Order Lifecycle and Allocation

### Order status

`CREATED → ALLOCATED → PICKING → PACKED → DISPATCHED → DELIVERED`, or `CANCELLED` before packing. Every change is saved in the status history with user and time.

### Allocation steps

1. Find warehouses that have stock for the order lines. Stock that is expired or already reserved is ignored.
2. Compute the distance from each candidate warehouse to the delivery address (straight-line distance from coordinates).
3. If one or more warehouses can fill the whole order, choose the nearest. Ties go to the warehouse with less open work.
4. If none can, split the order across warehouses, nearest first, when splitting is allowed.
5. If total stock is still not enough, the order is rejected with a clear message.
6. For each line, reserve stock location by location, **earliest expiry first**, and create one fulfillment per warehouse.
7. Create pick tasks, assign them by workload and order the pick lines by location pick sequence.

Steps 6 and 7 happen in one database transaction. If anything fails, the order stays `CREATED`.

### Fulfillment chain

```
sales_order → sales_order_line → fulfillment (per warehouse) → fulfillment_line
            → reservation (location and batch) → pick_task_line → stock_movement
```

## 7. Inbound and Inventory Rules

| Rule | Behaviour |
| --- | --- |
| Receiving | Accepted plus damaged equals received. Over-receipt beyond the ordered quantity is refused |
| Expiry-tracked products | Batch number and expiry date required at receiving |
| Location suggestion | Fast-moving goods go to locations with a low pick sequence. Near-expiry goods go to front locations |
| Putaway | Worker scans or confirms location and quantity. Stock moves from the staging location to the shelf |
| Available stock | On hand minus reserved |
| Reservation | Reserved stock cannot be used by another order |
| Pick | Confirming a pick reduces on hand and consumes the reservation |
| Short pick | Reason recorded, the missing quantity is re-allocated or reported |
| Adjustment | Changes stock only after approval, and writes an ADJUSTMENT movement |
| Transfer between warehouses | Source stock leaves immediately and shows as in transit until received |
| Expired stock | Excluded from allocation and listed in expiry monitoring |

## 8. Data Model

One PostgreSQL database for the core, with `warehouse_id` on warehouse-owned tables, giving one global view of stock. Other services have their own databases.

| Module | Main tables |
| --- | --- |
| Identity | `app_user` |
| Master data | `warehouse`, `storage_location`, `product`, `supplier`, `customer`, `customer_address` |
| Inbound | `purchase_order`, `purchase_order_line`, `goods_receipt`, `goods_receipt_line`, `putaway_task`, `batch` |
| Inventory | `inventory_balance`, `stock_movement`, `stock_transfer`, `stock_transfer_line`, `stock_adjustment`, `cycle_count`, `cycle_count_line` |
| Sales | `sales_order`, `sales_order_line`, `order_status_history` |
| Fulfillment | `fulfillment`, `fulfillment_line`, `reservation`, `pick_task`, `pick_task_line`, `shipment` |
| Common | `audit_log`, `outbox_event`, `processed_event` |

### Key design points

- **IDs** are UUIDs, safe to pass between services.
- **`inventory_balance`** holds `on_hand`, `reserved` and a `version`. Check constraints enforce `on_hand >= 0` and `reserved <= on_hand`. One row exists per location, product and batch.
- **`stock_movement`** is an append-only ledger. Rows are never updated or deleted.
- **Header and line tables:** a header holds what is true for the whole document, and each line holds one item. This is how one order has many products and how one pick task visits many locations.
- **Snapshots:** `sales_order` stores its own copy of the delivery address, and `sales_order_line` stores the SKU and product name, so later edits never change old orders.
- **Soft delete:** master data uses an `active` flag.
- **Migrations:** every schema change is a Flyway migration under `src/main/resources/db/migration`. Applied migrations are never edited.

## 9. API Overview

*Planned.* All endpoints are under `/api/v1`, use JSON and need a JWT except login and the e-commerce intake (which uses its own credentials). Full documentation will be in Swagger UI.

| Area | Examples |
| --- | --- |
| Auth | `POST /auth/login` |
| Warehouses and users | `POST /warehouses`, `POST /users`, `PATCH /users/{id}` |
| Master data | `/products`, `/storage-locations`, `/suppliers`, `/customers` |
| Inbound | `POST /purchase-orders`, `POST /goods-receipts`, `GET /putaway-tasks`, `POST /putaway-tasks/{id}/complete` |
| Inventory | `GET /inventory`, `GET /stock-movements`, `POST /stock-transfers`, `POST /stock-adjustments`, `POST /cycle-counts` |
| Orders | `POST /orders`, `POST /orders/{id}/cancel`, `GET /orders/{id}/history` |
| Fulfillment | `GET /pick-tasks`, `POST /pick-tasks/{id}/lines/{lineId}/confirm`, `POST /fulfillments/{id}/pack` |
| Shipping | `POST /shipments`, `POST /shipments/{id}/dispatch`, `PATCH /shipments/{id}/status` |
| Reports | `GET /reports/inventory`, `/reports/stock-movements`, `/reports/orders`, `/reports/warehouse-performance` |
| Integration | `POST /integration/orders` (e-commerce intake) |

Errors use a common format with a code and a message, and the correct HTTP status (400 validation, 401 not logged in, 403 not allowed, 404 not found, 409 conflict, such as duplicate or insufficient stock).

## 10. Events

*Planned.* Services publish events through the outbox and communicate over Kafka. Each event has a unique ID, a type, a time and a version.

| Event | Published by | Consumed by | Purpose |
| --- | --- | --- | --- |
| `OrderReceived` | Integration | Core | Create an order from the website |
| `OrderAllocated` | Core | Reporting | Order assigned to warehouses |
| `StockMoved` | Core | Reporting | Keep stock and movement reports current |
| `PickLineCompleted` | Core | Reporting | Picking accuracy |
| `OrderDispatched` | Core | Notification, Reporting | Email the customer, update reports |
| `OrderDelivered` | Core | Notification, Reporting | Email the customer, update reports |
| `OrderCancelled` | Core | Reporting | Update reports |

## 11. Consistency, Concurrency and Reliability

| Concern | Approach |
| --- | --- |
| Overselling | Optimistic locking on stock rows with retry, and database checks. Pessimistic locking only if needed for very busy items |
| Atomic operations | Reservation, task creation and status change in one transaction |
| Lost events | **Outbox pattern:** the event is saved in the same transaction as the data change, then published to Kafka |
| Repeated events | **Idempotent consumers:** a table of processed event IDs makes a repeated event do nothing |
| Duplicate orders | Unique constraint on source system and external order ID |
| Scanner retries | Confirmation requests are safe to repeat |
| Service failure | Retries, circuit breaker on service calls, dead-letter topics for messages that keep failing |
| Reports behind by seconds | Accepted. Reporting is eventually consistent |

## 12. Security

- JWT authentication. The token carries user ID, role and warehouse. Services check it locally.
- Role and warehouse checks on every request. A user of one warehouse cannot see or change another warehouse's data.
- Passwords stored as hashes. A general "invalid email or password" message is returned, so attackers cannot tell which part was wrong.
- Account lock after repeated failed logins.
- Audit log for sensitive changes: user and role changes, adjustments and approvals.

## 13. Configuration

*Planned.* Business values are settings, not code.

| Setting | Meaning | Default |
| --- | --- | --- |
| `storesync.security.max-failed-attempts` | Wrong logins before lock | 5 |
| `storesync.security.lock-minutes` | Lock duration | 15 |
| `storesync.security.jwt-expiry-minutes` | Token lifetime | 60 |
| `storesync.inventory.expiry-alert-days` | Days before expiry to alert | 30 |
| `storesync.sourcing.allow-split` | Allow splitting orders across warehouses | true |
| `storesync.receiving.over-receipt-tolerance` | Allowed over-receipt percentage | 0 |

## 14. Tech Stack

| Area | Technology |
| --- | --- |
| Language and framework | Java 21, Spring Boot, Spring Data JPA, Bean Validation |
| Security | Spring Security, JWT |
| Database | PostgreSQL, Flyway |
| Messaging | Apache Kafka |
| Microservice tools | Spring Cloud Gateway, Resilience4j, Micrometer tracing |
| API documentation | springdoc OpenAPI (Swagger UI) |
| Testing | JUnit 5, Mockito, Testcontainers |
| DevOps | Docker, Docker Compose, GitHub Actions |
| Optional | Spring AI assistant for read-only questions about stock and orders |

## 15. Project Structure

```
storesync/
├── src/main/java/com/storesync/
│   ├── identity/        users, login, tokens
│   ├── master/          warehouses, products, locations, suppliers, customers
│   ├── inbound/         purchase orders, receiving, putaway
│   ├── inventory/       balances, movements, transfers, adjustments, counts
│   ├── sales/           orders and status history
│   ├── fulfillment/     allocation, reservation, picking, packing, shipment
│   └── common/          errors, audit, outbox, shared utilities
├── src/main/resources/
│   ├── application.yml
│   └── db/migration/    Flyway migrations
├── src/test/            unit and integration tests
├── docker-compose.yml
├── .github/workflows/   CI build
└── docs/                requirements, database design, diagrams
```

Each module keeps its own controllers, services, repositories and entities. Other modules use only its public interface.

## 16. Getting Started

**Prerequisites:** Java 21, Maven, Docker.

```bash
git clone https://github.com/<your-username>/storesync.git
cd storesync
docker compose up -d          # starts PostgreSQL (and Kafka when added)
./mvnw spring-boot:run        # starts StoreSync Core
```

| URL | Purpose |
| --- | --- |
| `http://localhost:8080/actuator/health` | Health check |
| `http://localhost:8080/swagger-ui.html` | API documentation |

Database migrations run automatically at startup.

## 17. Testing

| Level | What is tested |
| --- | --- |
| Unit tests | Allocation, route ordering, expiry rules, status changes |
| Integration tests | APIs and repositories against a real PostgreSQL started by Testcontainers |
| Concurrency tests | Many orders at once for limited stock: exactly the available quantity is reserved and stock never goes negative |
| Event tests | Outbox publishing and repeated events (with Kafka in Testcontainers once added) |
| Security tests | Role and warehouse access rules |

Run everything with `./mvnw verify`. The same command runs in the CI build on every push.

## 18. Demo Scenarios

1. **Last unit:** two orders for the last unit at the same time. One succeeds, one fails, and stock never goes negative.
2. **Split order:** an order that needs two warehouses is split, and each warehouse picks its part.
3. **Duplicate order:** the same website order sent twice creates one order and one email.
4. **Expiry:** two batches of one product, the earlier expiry is reserved first, and expired stock is never allocated.
5. **Transfer:** a warehouse runs low, stock is sent from another warehouse, shows as in transit, and is available after receiving.

## 19. Scope and Limitations

**In scope:** one company with many warehouses, three order channels, the full inbound to delivery flow, inventory control, and reports.

**Not included:** returns, payments and pricing, live carrier integration, EDI for retail stores, advanced route optimization (the route uses location sequence, not a full shortest-path search), road-distance calculation (straight-line distance is used), and multi-company stock sharing (a third-party logistics model would add a company ID to the data).

## 20. Future Work

- Customer returns and inspection
- Home warehouse per customer and delivery-radius rules
- Carton and unit conversions
- Demand-based replenishment suggestions
- Batch and wave picking
- Road distance and carrier integration
- Spring AI assistant for plain-language questions about stock and orders
- Multi-company (third-party logistics) support

## License

MIT (change if needed)

## Author

Built by `<your name>`.
