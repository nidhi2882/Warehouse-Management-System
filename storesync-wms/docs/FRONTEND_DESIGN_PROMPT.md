# Frontend Design Prompt: StoreSync WMS

Paste everything below the line into your AI design or coding tool. Build the frontend checkpoint by checkpoint, in step with the backend (see `PHASE1_IMPLEMENTATION_PLAN.md`).

---

## Role

You are a senior frontend engineer and product designer. Build the web frontend for **StoreSync**, a multi-warehouse management system. It is used by warehouse staff, so it must be fast, clear and hard to misuse. Prefer plain, functional screens over decoration.

## Tech stack

- React 18 with Vite and TypeScript
- React Router v6
- TanStack Query for server state; Axios for HTTP
- Tailwind CSS with shadcn/ui components (or Material UI if preferred; pick one and stay consistent)
- React Hook Form with Zod for forms and validation
- Recharts for the Owner dashboard
- Backend base URL from `VITE_API_BASE_URL` (default `http://localhost:8085/api`)

## API contract

Every response has this shape:

```json
{ "success": true, "message": "optional", "data": { }, "timestamp": "..." }
{ "success": false, "errorCode": "NOT_FOUND", "message": "...", "errors": { "field": "message" }, "timestamp": "..." }
```

- Auth: `POST /auth/login` returns a JWT. Send `Authorization: Bearer <token>` on every request.
- On `401` log out and redirect to `/login`. On `403` show a "no permission" message and do not log out.
- `400 VALIDATION_ERROR` returns an `errors` map: show each message under its field.
- `409 INSUFFICIENT_STOCK`, `409 CONCURRENT_UPDATE`, `422 BUSINESS_RULE_VIOLATION`: show `message` in a toast or inline banner.
- Put one Axios instance and one error-handling helper in `src/api/`. No per-screen response parsing.
- Times arrive as ISO strings with offset. Display in `Asia/Kolkata` using `toLocaleString('en-IN', { timeZone: 'Asia/Kolkata' })`.

## Roles and navigation

Menus and routes depend on the logged-in user's role. Hide what the role cannot use, and also guard routes.

| Role | Menu |
|---|---|
| OWNER | Dashboard, Warehouses, Users, Products, Suppliers, Customers, Stock, Purchase Orders, Orders, Transfers, Audit Log |
| WAREHOUSE_MANAGER | Warehouse switcher, Stock, Low Stock, Purchase Orders, Receiving (GRN), Putaway Tasks, Adjustments, Transfers, Locations, Products, Suppliers |
| SALES_MANAGER | Warehouse switcher, Orders, Allocation Review, Pick Tasks, Ready to Ship |
| WORKER | My Tasks (single screen) |

- Managers with several warehouses get a **warehouse switcher** in the header; the selected warehouse scopes all lists.
- Header shows user name, role, notification bell with unread count, logout.
- Notifications: poll `GET /notifications/unread` every 15 seconds. Clicking one opens the related record and marks it read.

## Screens to build

### Shared
- Login
- Layout shell with role-based sidebar, header, toasts
- 403 and 404 pages
- Reusable: data table (search, filter, pagination), status badge, confirm dialog, quantity input, empty state, loading skeleton

### Owner
- **Dashboard**: cards (total SKUs, low-stock count, pending POs, open tasks, orders in pipeline, transfers in transit); stock-by-warehouse bar chart; order pipeline by status; transfer status list with in-transit quantities; recent audit entries.
- **Warehouses**: list and create/edit form (code, name, address, city and state dropdowns, active). Sub-view for storage locations (zone, row, shelf, bin, type).
- **Users**: list and create/edit (name, email, phone, role, active) with a multi-select to assign warehouses. Do not ask for latitude or longitude anywhere.
- **Audit Log**: filter by user, entity, date range.

### Master data (Owner and managers per permission)
- Products, Suppliers (with product links), Customers, Reorder levels per product and warehouse.

### Stock (all non-worker roles, scoped to warehouse)
- Stock table: product, location, on hand, reserved, **available**, with warehouse filter and an "incoming" column for in-transit.
- Product detail with its **movement history** (type, quantity, from, to, reason, user, time).
- Low-stock list (available at or below reorder level) with a "Create PO" action.
- **Manual adjustment** form: product, location, quantity (+ or −), reason dropdown (DAMAGE, LOSS, COUNT_CORRECTION, FOUND, OTHER), note. Warehouse manager only.

### Inbound (Warehouse Manager)
- **Purchase Orders**: list with status filter; create form (supplier, expected date, line items); detail page with status actions (Send, Cancel).
- **Receive goods (GRN)** from a PO: table of lines showing ordered, previously received, and inputs for received, accepted, damaged; validate `received = accepted + damaged`; damage reason and optional photo URL when damaged > 0; confirm button.
- **Putaway**: after confirm, create putaway tasks (product, quantity, suggested bin, worker dropdown limited to this warehouse's workers).

### Outbound (Sales Manager)
- **Orders list** with status filter and a "needs review" filter; **create order** form (customer, shipping address, line items, with unit price).
- **Allocation review** screen for one order: each line shows the proposed warehouse(s) and quantities, a badge for "same warehouse", "same city" or "needs manual", and a dropdown to change the warehouse (showing available stock per warehouse). Buttons: Re-run allocation, Approve. Handle the "stock changed, re-run allocation" error clearly.
- **Pick tasks**: create tasks from approved allocations and assign workers.
- **Order detail** with a status timeline (New, Approved, Picking, Packed, Ready to Ship, Shipped) and actions: Mark packed, Ready to ship, Hand over, Cancel (not allowed after shipped).

### Transfers
- Request form (from warehouse, to warehouse, items), approve (source manager), status timeline (Requested, Approved, Picking, In Transit, Received, Closed), receive form with received and damaged per line, putaway tasks.

### Worker (mobile-first)
- **My Tasks**: card list sorted by newest, filter All, Assigned, In progress, Completed. Each card: task type badge (Putaway, Pick, Transfer Pick), product name and SKU, quantity, **from location to location**, order or PO reference.
- Large buttons: **Start**, **Complete**. For picks, a **Report short pick** action asking for the quantity actually picked and a note.
- Optimistic status updates; pull to refresh or 15-second polling; large tap targets (min 48px); readable in a bright warehouse.

## Behaviour rules

- All data-changing buttons: disable while loading, show success or error toast, invalidate the relevant queries.
- Confirm dialogs for Cancel, Approve and Hand over.
- Never let the UI send an impossible action: show only the actions valid for the current status. The backend still enforces rules.
- Show **available** (on hand minus reserved) everywhere stock is displayed; show on hand and reserved as secondary values.
- Status badge colours (consistent everywhere): grey for draft/new, blue for in progress or sent, amber for needs review or partial, green for completed or received or shipped, red for cancelled or short.
- Forms show field-level errors from the `errors` map.
- Quantities are positive integers; block decimals and negatives except in adjustments.
- Empty states explain what to do next ("No purchase orders yet. Create one from the Low Stock list.").

## Design guidelines

- Clean, dense-but-readable business UI. Neutral palette with one accent colour. Light mode first; dark mode optional.
- Desktop-first for managers and Owner (sidebar layout, tables). Mobile-first for Worker.
- Accessible: labelled inputs, keyboard navigation, sufficient contrast, status never conveyed by colour alone (add text).
- Consistent spacing and typography; one table component and one form layout reused everywhere.

## Project structure

```
src/
 ├── api/            axios instance, error helper, per-module API functions
 ├── auth/           AuthContext, login page, route guards, role helper
 ├── components/     shared UI (DataTable, StatusBadge, ConfirmDialog, ...)
 ├── features/
 │    ├── warehouses/ users/ products/ suppliers/ customers/
 │    ├── inventory/ procurement/ orders/ transfers/
 │    ├── tasks/ notifications/ dashboard/ audit/
 ├── layouts/        shell, sidebar, header
 ├── hooks/
 ├── types/          TypeScript types matching backend DTOs
 └── routes.tsx
```

## Build order

1. Project setup, Axios client, auth, login, layout shell, role-based routing, toasts.
2. Warehouses, users and assignments, locations, master data screens.
3. Stock views, movement history, adjustment form.
4. Worker task screen and notification bell.
5. Inbound: PO, GRN, putaway.
6. Outbound: orders, allocation review, pick tasks, order timeline.
7. Transfers.
8. Owner dashboard and audit log.
9. Polish: loading and empty states, error pages, responsive fixes, demo seed walkthrough.

For each step, build against the real backend endpoint when it exists. Until then, mock responses using the contract above with a typed mock layer that is easy to remove.

## Out of scope (Phase 1)

Customer-facing portal, shipment tracking and carrier integration, barcode scanning, email or SMS, returns, batch and expiry tracking, map views, real-time WebSockets (use polling).

## Deliverable for each step

Working screens, typed API functions, reusable components, and a short note listing the routes added and which backend endpoints each screen calls.
