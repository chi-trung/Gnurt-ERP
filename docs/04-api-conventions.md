# 04 — API Conventions & Endpoint Catalog (`gnurt-erp`)

Base URL: **`/api/v1`**  
OpenAPI / Swagger UI: **`/swagger-ui.html`**  
Content Type: `application/json` (except Excel/PDF downloads and multipart file uploads).

---

## 1. Standard Response Envelope

### Success Response
```json
{
  "success": true,
  "data": { },
  "message": "OK",
  "timestamp": "2026-12-24T14:20:00Z",
  "traceId": "8f3a1c2d"
}
```

### Paginated List Response
Query params: `?page=0&size=20&sort=createdAt,desc&search=...&status=...&fromDate=2026-01-01&toDate=2026-12-31`
```json
{
  "success": true,
  "data": {
    "items": [ ],
    "page": 0,
    "size": 20,
    "totalElements": 148,
    "totalPages": 8
  },
  "timestamp": "2026-12-24T14:20:00Z",
  "traceId": "8f3a1c2d"
}
```

### Error Response
```json
{
  "success": false,
  "error": {
    "code": "INSUFFICIENT_STOCK",
    "message": "Available stock for SKU-LAP-001 in WH-HCM is 3, requested 5.",
    "details": [
      { "field": "lines[0].qty", "message": "Exceeds available stock (3)" }
    ]
  },
  "timestamp": "2026-12-24T14:20:00Z",
  "traceId": "8f3a1c2d"
}
```

### Standard Error Codes
| HTTP | Code | Meaning |
| --- | --- | --- |
| `400` | `VALIDATION_ERROR` | Invalid request body / Jakarta validation failure |
| `400` | `INVALID_STATE_TRANSITION` | Document action not allowed in current status |
| `400` | `UNBALANCED_JOURNAL_ENTRY` | `SUM(debit) != SUM(credit)` |
| `400` | `FISCAL_PERIOD_CLOSED` | Posting date falls inside a closed period |
| `401` | `UNAUTHORIZED` | Missing/expired/invalid JWT |
| `403` | `FORBIDDEN` | User lacks required RBAC permission |
| `404` | `RESOURCE_NOT_FOUND` | Entity not found |
| `409` | `DUPLICATE_RESOURCE` | Unique code/SKU/email already exists |
| `409` | `OPTIMISTIC_LOCK_CONFLICT` | Record was modified by another user (`@Version` mismatch) |
| `422` | `INSUFFICIENT_STOCK` | Available stock insufficient for reservation/delivery |
| `422` | `CREDIT_LIMIT_EXCEEDED` | Customer AR balance + SO total exceeds credit limit |
| `422` | `OVER_RECEIVING_NOT_ALLOWED` | GRN quantity exceeds remaining PO quantity |
| `500` | `INTERNAL_ERROR` | Unexpected server error (never expose stack trace) |

---

## 2. Authentication & Security Flow
- **Access Token:** Short-lived JWT (`15–30 minutes`), sent in `Authorization: Bearer <token>`. Contains `sub` (userId), `email`, `branchId`, `roles`, and `permissions` (or loaded via cache).
- **Refresh Token:** Long-lived opaque random token (`7–14 days`), stored hashed (`SHA-256`) in `refresh_tokens`, rotated on every refresh. Prefer `HttpOnly; SameSite=Lax` cookie or secure body exchange.
- **Logout:** Revokes current refresh token row in DB.
- **Idempotency:** Posting/payment endpoints (`POST .../confirm`, `POST .../post`, `POST /accounting/payments`) accept `Idempotency-Key: <uuid>` header.

---

## 3. REST Endpoint Catalog

### Auth & Identity (`/api/v1/auth`, `/api/v1/identity`)
- `POST   /auth/login` — Email/password login → access + refresh token + user profile/permissions
- `POST   /auth/refresh` — Rotate refresh token → new access token
- `POST   /auth/logout` — Revoke refresh token
- `GET    /auth/me` — Current user, roles, permissions, branch
- `GET|POST|PUT  /identity/users`, `PATCH /identity/users/{id}/status`
- `GET|POST|PUT  /identity/roles`, `PUT /identity/roles/{id}/permissions`
- `GET           /identity/permissions`
- `GET           /identity/audit-logs` (filter by `entityType`, `entityId`, `actorId`, `fromDate`, `toDate`)

### Master Data (`/api/v1/masterdata`)
- `GET|PUT       /masterdata/company-settings`
- `GET|POST|PUT  /masterdata/branches`
- `GET|POST|PUT  /masterdata/departments`
- `GET|POST|PUT  /masterdata/warehouses`
- `GET|POST|PUT  /masterdata/categories`
- `GET|POST|PUT  /masterdata/uoms`
- `GET|POST|PUT  /masterdata/taxes`
- `GET|POST|PUT  /masterdata/products`, `POST /masterdata/products/import-excel`, `GET /masterdata/products/export-excel`
- `GET|POST|PUT  /masterdata/customers`, `GET /masterdata/customers/{id}/ar-summary`
- `GET|POST|PUT  /masterdata/suppliers`, `GET /masterdata/suppliers/{id}/ap-summary`
- `GET|POST|PUT  /masterdata/accounts` (Chart of Accounts)

### Purchasing / P2P (`/api/v1/purchasing`)
- `GET|POST|PUT  /purchasing/requisitions`, `POST .../submit`, `POST .../approve`, `POST .../reject`, `POST .../convert-to-po`
- `GET|POST|PUT  /purchasing/orders`, `POST .../submit`, `POST .../approve`, `POST .../reject`, `POST .../cancel`, `GET .../{id}/pdf`
- `GET|POST|PUT  /purchasing/rfqs`, `GET /purchasing/rfqs/{id}`, `POST /purchasing/rfqs/{id}/bids` (add/update supplier bid, opens the RFQ), `GET /purchasing/rfqs/{id}/comparison` (bid comparison matrix with lowest unit price, shortest lead time and 70/30 weighted score), `POST /purchasing/rfqs/{id}/award` (`{ bidId, warehouseId }` → marks the bid AWARDED and creates a Draft PO atomically; `RFQ-YYYY-00001` numbering)
- `GET|POST|PUT  /purchasing/bills`, `POST .../post`, `POST .../cancel`
- `GET           /purchasing/bills/{id}/three-way-match` (PO vs GRN vs Bill line comparison; returns `{ billId, billNo, poNo, tolerancePct, overallStatus, lines[] }`)
  - `POST /purchasing/bills/{id}/post` accepts an optional body `{ "overrideMismatch": true, "overrideReason": "..." }` (requires `purchasing:bill:override`, e.g. DIRECTOR/ADMIN); mismatches without a valid override return `422 THREE_WAY_MATCH_FAILED` with `error.details[]` line variances.

### Inventory (`/api/v1/inventory`)
- `GET           /inventory/balances` (filter by `warehouseId`, `productId`, `lowStockOnly`)
- `GET           /inventory/ledger` (filter by `warehouseId`, `productId`, `movementType`, `fromDate`, `toDate`)
- `GET|POST|PUT  /inventory/grns`, `POST .../{id}/confirm`, `POST .../{id}/cancel`, `GET .../{id}/pdf`
- `GET|POST|PUT  /inventory/dos`, `POST .../{id}/confirm`, `POST .../{id}/cancel`, `GET .../{id}/pdf`
- `GET|POST|PUT  /inventory/transfers`, `POST .../{id}/complete`, `POST .../{id}/cancel`
- `GET|POST|PUT  /inventory/adjustments`, `POST .../{id}/submit`, `POST .../{id}/approve`, `POST .../{id}/reject`
- `GET           /inventory/reorder-suggestions` (filters `status`, `warehouseId`, `search`), `POST /inventory/reorder-suggestions/scan` (idempotent OPEN suggestions), `POST /inventory/reorder-suggestions/generate-pr` (`{ suggestionIds }` → Draft PRs grouped by branch), `POST /inventory/reorder-suggestions/{id}/dismiss` — formula `netAvailable = available_qty + incoming_po_qty`, `suggestedQty = max(max_stock_level - netAvailable, min_stock_level)` or `max(min_stock_level × 2 − netAvailable, min_stock_level)`
- `GET           /inventory/serials` (filters `search`, `productId`, `warehouseId`, `status`; `inventory:stock:read`), `GET /inventory/serials/warranty/{serialNo}` (lifecycle + `underWarranty` + `daysRemaining`), `POST /inventory/serials/register` (`inventory:grn:write`, bulk unique serials, `409 DUPLICATE_RESOURCE`), `POST /inventory/serials/dispatch` (`inventory:do:confirm`, marks `DELIVERED` and stamps `warranty_end_date = delivered_date + warranty_months`)

### Sales / O2C (`/api/v1/sales`)
- `GET|POST|PUT  /sales/quotations`, `POST .../send`, `POST .../accept`, `POST .../convert-to-so`
- `GET|POST|PUT  /sales/price-lists` (customer-tier price lists `RETAIL`/`WHOLESALE`/`VIP` with volume breaks; overlapping active rules for the same tier/product/minQty return `409 DUPLICATE_RESOURCE`), `GET /sales/price-lists/resolve?customerId=&productId=&qty=&asOfDate=` → `{ matched, priceListCode, tier, unitPrice, discountRate, minQty, finalUnitPrice }` with fallback to the product sale price (`matched: false`)
- `GET|POST|PUT  /sales/orders`, `POST .../submit`, `POST .../approve`, `POST .../reject`, `POST .../cancel`, `GET .../{id}/pdf`
- `GET|POST|PUT  /sales/invoices`, `POST .../post`, `POST .../cancel`, `GET .../{id}/pdf`
- `GET|POST|PUT  /sales/returns`, `POST .../submit`, `POST .../approve`, `POST .../receive`, `POST .../cancel`

### Accounting (`/api/v1/accounting`)
- `GET|POST      /accounting/fiscal-periods`, `POST .../{id}/close`, `POST .../{id}/reopen`
- `GET|POST|PUT  /accounting/journal-entries`, `POST .../{id}/post`, `POST .../{id}/reverse`
- `GET|POST|PUT  /accounting/payments`, `POST .../{id}/post`, `POST .../{id}/cancel` (handles both AR `RECEIPT` and AP `PAYMENT`)
- `GET /accounting/bank-reconciliation/statements`, `GET /accounting/bank-reconciliation/statements/{id}/lines`, `POST /accounting/bank-reconciliation/import-csv` (multipart `file`, `accountCode` default `1020`; CSV `transaction_date,reference,description,amount`, positive = inflow/AR, negative = outflow/AP), `POST /accounting/bank-reconciliation/reconcile` (`{ lineIds, overrides? }` → posts POSTED payments with `Idempotency-Key: bank-recon-{lineId}` and marks lines `RECONCILED`) — matching: doc number in reference/description + exact amount = `1.00`, unique exact amount = `0.75`
- `GET /accounting/budgets?fiscalPeriodId=&departmentId=`, `POST /accounting/budgets`, `PUT /accounting/budgets/{id}` (`accounting:period:manage`), `GET /accounting/budgets/vs-actual` (`accounting:report:read`) — `actualAmount = SUM(debit − credit)` of posted journal lines in the fiscal period, `utilizationPct = actual / budget × 100`, status `OK` (< threshold) / `WARNING` (≥ threshold, ≤ 100) / `EXCEEDED` (> 100)
- `GET           /accounting/reports/general-ledger`
- `GET           /accounting/reports/trial-balance`
- `GET           /accounting/reports/profit-and-loss`
- `GET           /accounting/reports/ar-aging`
- `GET           /accounting/reports/ap-aging`

### HRM (`/api/v1/hrm`) — Phase 5
- `GET|POST|PUT  /hrm/employees`
- `GET|POST      /hrm/attendance`
- `GET|POST      /hrm/leave-requests`, `POST .../{id}/approve`, `POST .../{id}/reject`
- `GET|POST      /hrm/payroll-runs`, `POST .../{id}/approve`, `POST .../{id}/post`, `POST .../{id}/pay`

### Reporting & Files (`/api/v1/reporting`, `/api/v1/files`)
- `GET           /reporting/dashboard/summary` (KPI cards + low stock alerts + pending approvals; optional `branchCode` scopes every KPI to one branch, blank = company-wide)
- `GET           /reporting/dashboard/trend` (dense monthly series `{ month, revenue, cogs, grossProfit, invoiceCount }`; query `months` 1–24 default 6, optional `branchCode`; empty months return zeroes)
- `GET           /reporting/traceability?entityType={PR|PO|GRN|BILL|QT|SO|DO|INVOICE|RETURN}&entityId={uuid}` (`reporting:dashboard:read`) — returns `{ rootType, rootId, nodes[], edges[] }` lineage graph with route per node

### Notifications — Real-time Center & SSE (`/api/v1/notifications`) — Phase 7 (#109)
- `GET    /notifications?unreadOnly=false` (authenticated) — notifications addressed to the current user or any of their roles
- `GET    /notifications/stream` (`text/event-stream`, authenticated) — SSE stream pushing `notification` events via `SseEmitter` registry with a 30s heartbeat
- `POST   /notifications/{id}/read`, `POST /notifications/read-all` (authenticated)
- `POST   /notifications/scan-sla` (`reporting:dashboard:read`) — creates `WARNING` notifications for PR/PO/SO/Stock Adjustment/Leave Request pending approval > 24h (idempotent per document)
- Document submit/approve/reject audit events are turned into `INFO`/`WARNING` notifications automatically for the responsible role.

### Approvals — Rules Engine (`/api/v1/approvals`) — Phase 7 (#108)
- `GET|POST /approvals/rules`, `PUT /approvals/rules/{id}` (`identity:role:manage`) — configurable multi-level rules with ordered steps (`PR`, `PO`, `SO`, `STOCK_ADJUSTMENT`, `LEAVE_REQUEST`); 5 default rules are seeded (`PO_LOW`, `PO_MID`, `PO_HIGH`, `SO_STD`, `PR_STD`)
- `GET    /approvals/instances?docType=...&docId=...` (authenticated) — full step timeline for a document
- `POST   /approvals/instances/initiate` (authenticated) — manual initiation for a document
- `POST   /approvals/instances/{id}/act` (authenticated) — `{ "action": "APPROVE" | "REJECT", "reason"?: "..." }`; caller must hold the step's `required_role_code` (or ADMIN), REJECT requires a non-empty reason
- `GET           /reporting/exports/sales-summary` (Excel)
- `GET           /reporting/exports/inventory-valuation` (Excel, filter `warehouseId`, `asOfDate`)
- `GET           /reporting/exports/trial-balance` (Excel, filter `fromDate`, `toDate`)
- `POST          /files/upload` (multipart upload into MinIO/object storage; `file`, `entityType`, `entityId`)
- `GET           /files` (list attachments, optional `entityType`, `entityId` filters)
- `GET           /files/{id}/download`
