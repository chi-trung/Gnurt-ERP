# Backend Design — Issue #22: Products, Customers & Suppliers APIs with Excel Import/Export

- **Issue:** #22
- **Implementation PR:** `features/Implementation_MasterDataPartnersApi` (cross-linked in PR body)
- **Spec Reference:** `docs/01-domain-overview.md#4` (Field-Level Visibility Rule),
  `docs/03-database-erd.md#v2--masterdata`, `docs/04-api-conventions.md#3`

## 1. Migration `V4__init_masterdata_partners.sql`

Core master data (`warehouses`, `categories`, `uoms`, `taxes`, `accounts`) arrives in `V3`
(issue #5); this migration adds the three partner/product tables.

| Table | Columns |
| --- | --- |
| `products` | `id`, `sku UNIQUE`, `barcode NULL`, `name`, `category_id FK`, `uom_id FK`, `default_tax_id FK NULL`, `standard_cost NUMERIC(19,4)`, `sale_price NUMERIC(19,4)`, `min_stock_level NUMERIC(19,4)`, `image_url NULL`, `is_active`, `version`, audit cols |
| `customers` | `id`, `code UNIQUE`, `name`, `tax_code NULL`, `email`, `phone`, `address`, `payment_terms_days INT DEFAULT 30`, `credit_limit NUMERIC(19,4) DEFAULT 0`, `is_active`, `version`, audit cols |
| `suppliers` | `id`, `code UNIQUE`, `name`, `tax_code NULL`, `email`, `phone`, `address`, `payment_terms_days INT DEFAULT 30`, `is_active`, `version`, audit cols |

All money/quantity columns are `BigDecimal` / `NUMERIC(19,4)`. `version` is a JPA `@Version`
column for optimistic locking on mutable master records.

## 2. Endpoints (`/api/v1/masterdata`)

| Method | Path | Authority |
| --- | --- | --- |
| `GET` | `/products` (`page`, `size`, `search`, `isActive`, `categoryId`, `sort`) | `masterdata:product:read` |
| `GET` | `/products/{id}` | `masterdata:product:read` |
| `POST` | `/products` | `masterdata:product:write` |
| `PUT` | `/products/{id}` | `masterdata:product:write` |
| `POST` | `/products/import-excel` (`multipart/form-data`, field `file`) | `masterdata:product:write` |
| `GET` | `/products/export-excel` | `masterdata:product:read` |
| `GET` | `/customers` (`page`, `size`, `search`, `isActive`) | `masterdata:partner:read` |
| `GET` | `/customers/{id}` | `masterdata:partner:read` |
| `POST` · `PUT /{id}` | `/customers` | `masterdata:partner:write` |
| `GET` | `/customers/{id}/ar-summary` | `masterdata:partner:read` |
| `GET` | `/suppliers` (`page`, `size`, `search`, `isActive`) | `masterdata:partner:read` |
| `GET` | `/suppliers/{id}` | `masterdata:partner:read` |
| `POST` · `PUT /{id}` | `/suppliers` | `masterdata:partner:write` |
| `GET` | `/suppliers/{id}/ap-summary` | `masterdata:partner:read` |

`PUT /{id}` is a **partial update** (null fields are left unchanged) so inline toggles like
`PUT /products/{id} {"isActive": false, "reason": "discontinued"}` work without sending the
whole record. `isActive=false` is a soft deactivate; master data is never hard-deleted.

### Product response & field-level visibility
```json
{
  "id": "…", "sku": "SKU-LAP-001", "barcode": "893…", "name": "Dell Latitude 5440",
  "categoryId": "…", "categoryName": "Laptops & Computers",
  "uomId": "…", "uomCode": "PCS",
  "defaultTaxId": "…", "defaultTaxCode": "VAT10",
  "standardCost": 18500000.0000,
  "salePrice": 21900000.0000,
  "minStockLevel": 5.0000,
  "isActive": true, "version": 0
}
```
**Field-Level Visibility Rule (AGENTS.md / docs/01 §4):** `standardCost` is only serialised
when the caller holds `inventory:cost:read` (ADMIN, DIRECTOR, PURCHASING, ACCOUNTANT). For
`SALES` and any other role without that authority the `standardCost` property is **omitted**
from the JSON entirely (not `null`) — enforced on every product endpoint, the Excel export
and the import result echo.

### Partner responses
```json
// customers
{ "id": "…", "code": "CUS-001", "name": "Saigon Tech Solutions JSC", "taxCode": "0312345678",
  "email": "purchasing@saigontech.vn", "phone": "0901234567", "address": "…",
  "paymentTermsDays": 30, "creditLimit": 500000000.0000, "isActive": true, "version": 0 }

// suppliers
{ "id": "…", "code": "SUP-001", "name": "Dell Technologies Vietnam", "taxCode": "…",
  "email": "…", "phone": "…", "address": "…", "paymentTermsDays": 30, "isActive": true, "version": 0 }
```

### AR / AP summary
```json
// GET /customers/{id}/ar-summary
{ "customerId": "…", "creditLimit": 500000000.0000, "totalReceivable": 0.0000,
  "overdueAmount": 0.0000, "openInvoices": 0, "availableCredit": 500000000.0000 }
```
- Computed from real data: until the sales/accounting modules land (Phases 3+) there are no
  invoices/payments, so totals are `0` (not mock numbers) and `availableCredit = creditLimit - totalReceivable`.
- `GET /suppliers/{id}/ap-summary` returns the symmetric shape:
  `{ supplierId, totalPayable, overdueAmount, openBills }`.
- Both 404 for an unknown partner.

## 3. Validate on write
- `sku` / `code` unique (case-insensitive) → `409 DUPLICATE_RESOURCE`.
- `categoryId`, `uomId`, `defaultTaxId` must exist and be active → `404 RESOURCE_NOT_FOUND`.
- `standardCost`, `salePrice`, `minStockLevel`, `creditLimit` ≥ 0 (`@DecimalMin("0")`).
- `paymentTermsDays` between 0 and 365.
- Optimistic locking: `version` is returned on every read; when the update body carries a
  `version` that does not match the stored row, the API returns `409 OPTIMISTIC_LOCK_CONFLICT`
  (JPA `@Version` also catches concurrent writes).

## 4. Excel Import / Export (`Apache POI`)

**Export** `GET /masterdata/products/export-excel` → `application/vnd.openxmlformats-officedocument.spreadsheetml.sheet`
with headers:
`SKU | Barcode | Name | Category Code | UoM Code | Tax Code | Standard Cost | Sale Price | Min Stock Level`
Standard Cost column is left blank for users without `inventory:cost:read`.

**Import** `POST /masterdata/products/import-excel` (multipart `file`) accepts the same header
order and returns:
```json
{
  "success": true,
  "data": {
    "totalRows": 5, "created": 3, "updated": 0, "skipped": 0,
    "errors": []
  }
}
```
Rules:
- Rows are validated **before** anything is written; the first invalid row aborts the whole
  import with `400 VALIDATION_ERROR` and `details[]` entries shaped
  `{"field": "rows[4].categoryCode", "message": "Unknown category code 'CAT-XXX'"}`.
  Nothing is persisted when any row is invalid (no partial corruption).
- Valid rows: new `sku` → created; existing `sku` → updated (upsert). Category/UoM/Tax are
  resolved by code; costs parsed as `BigDecimal` (HALF_UP, scale 4); blank standard cost is
  treated as `0`.
- Non-`.xlsx` / unreadable files → `400 VALIDATION_ERROR` (`field = "file"`).

## 5. Acceptance Tests (Implementation PR)
- `SALES` calling `GET /masterdata/products` → JSON has **no** `standardCost` key; `ADMIN`/`ACCOUNTANT` do see it.
- Excel import with one invalid row → `400 VALIDATION_ERROR` with row-level `details[]` and zero rows written.
- Excel import with all valid rows → creates products; re-importing updates them (idempotent by SKU).
- Export returns an `.xlsx` with the expected headers and one row per product.
- Stale `version` in `PUT /products/{id}` → `409 OPTIMISTIC_LOCK_CONFLICT`.
- AR/AP summary endpoints return the documented shape and `404` for unknown ids.
