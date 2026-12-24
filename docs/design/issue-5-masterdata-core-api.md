# Backend Design — Issue #5: Master Data Core APIs & Chart of Accounts Seed

- **Issue:** #5
- **Implementation PR:** `features/Implementation_MasterDataCoreApi` (cross-linked in PR body)
- **Spec Reference:** `docs/01-domain-overview.md#3-standard-chart-of-accounts-coa-seed`,
  `docs/03-database-erd.md#v2--masterdata`, `docs/04-api-conventions.md#3-rest-endpoint-catalog`

## 1. Migration `V3__init_masterdata_core.sql`

> Numbering: `V1__init_shared_core.sql` (document_sequences) and `V2__init_identity.sql`
> (identity) are already applied on `main`, so master data core starts at **`V3`**.
> Products/customers/suppliers live in `V4` (issue #22).

| Table | Columns |
| --- | --- |
| `company_settings` | `id`, `company_name`, `tax_code`, `base_currency` (default `VND`), `address`, `email`, `phone`, `logo_url`, audit cols |
| `warehouses` | `id`, `branch_id FK branches`, `code UNIQUE`, `name`, `address`, `is_active`, audit cols |
| `categories` | `id`, `parent_id FK categories NULL`, `code UNIQUE`, `name`, `is_active`, audit cols |
| `uoms` | `id`, `code UNIQUE`, `name`, `is_active`, audit cols |
| `taxes` | `id`, `code UNIQUE`, `name`, `rate NUMERIC(7,4)`, `is_default BOOLEAN`, `is_active`, audit cols |
| `accounts` | `id`, `code UNIQUE`, `name`, `account_type (ASSET\|LIABILITY\|EQUITY\|REVENUE\|EXPENSE)`, `normal_balance (DEBIT\|CREDIT)`, `parent_id FK accounts NULL`, `is_postable BOOLEAN`, `is_active`, audit cols |

`branches` and `departments` already exist (owned by the `identity` module, `V2`). Master data
exposes them under `/api/v1/masterdata/**` but reads/writes them through the identity module's
public `IdentityFacade` — never by importing identity entities or repositories
(AGENTS.md §1).

## 2. Seeding (idempotent, `MasterDataSeeder`)

- **Company settings** row for *Gnurt Distribution Co., Ltd.* (`base_currency = VND`), created only when missing.
- **Chart of Accounts** — the 18 standard accounts from `docs/01-domain-overview.md §3`:

| Code | Name | Type | Normal balance |
| --- | --- | --- | --- |
| 1010 | Cash on Hand | ASSET | DEBIT |
| 1020 | Bank Account | ASSET | DEBIT |
| 1100 | Accounts Receivable (AR) | ASSET | DEBIT |
| 1200 | Inventory | ASSET | DEBIT |
| 1310 | Input VAT Receivable | ASSET | DEBIT |
| 2010 | Accounts Payable (AP) | LIABILITY | CREDIT |
| 2020 | GRNI Clearing | LIABILITY | CREDIT |
| 2110 | Output VAT Payable | LIABILITY | CREDIT |
| 2210 | Salaries Payable | LIABILITY | CREDIT |
| 3010 | Owner's Equity | EQUITY | CREDIT |
| 3020 | Retained Earnings | EQUITY | CREDIT |
| 4010 | Sales Revenue | REVENUE | CREDIT |
| 4020 | Sales Returns & Allowances | REVENUE | DEBIT |
| 5010 | Cost of Goods Sold (COGS) | EXPENSE | DEBIT |
| 5020 | Inventory Adjustment Loss | EXPENSE | DEBIT |
| 5030 | Inventory Adjustment Gain | REVENUE | CREDIT |
| 5110 | Salaries & Wages Expense | EXPENSE | DEBIT |
| 5190 | General Operating Expense | EXPENSE | DEBIT |

Matched by `code`; existing rows are never overwritten. No demo warehouses/categories are
seeded — the demo dataset arrives in Phase 6 (`DemoDataSeeder`).

## 3. Endpoints

All paths are prefixed with `/api/v1/masterdata`. Responses use the standard `ApiResponse`
envelope; list endpoints return a bare array except where noted.

| Method | Path | Notes |
| --- | --- | --- |
| `GET` | `/company-settings` | singleton company profile |
| `PUT` | `/company-settings` | update company profile |
| `GET` | `/branches` | list branches (via `IdentityFacade`) |
| `POST` · `PUT /{id}` | `/branches` | create / update branch |
| `GET` | `/departments` | list departments (via `IdentityFacade`) |
| `POST` · `PUT /{id}` | `/departments` | create / update department |
| `GET` | `/warehouses` | list warehouses with `branchCode`, `branchName` |
| `POST` · `PUT /{id}` | `/warehouses` | create / update warehouse |
| `GET` | `/categories` | list categories (`parentId`) |
| `POST` · `PUT /{id}` | `/categories` | create / update category |
| `GET` | `/uoms` | list units of measure |
| `POST` · `PUT /{id}` | `/uoms` | create / update UoM |
| `GET` | `/taxes` | list taxes (`rate`, `isDefault`) |
| `POST` · `PUT /{id}` | `/taxes` | create / update tax |
| `GET` | `/accounts` | list Chart of Accounts |
| `POST` · `PUT /{id}` | `/accounts` | create / update account |

### Update semantics (`PUT /{id}`)
`PUT` behaves as a **partial update**: only non-null fields are applied. This supports both
full edit forms and inline status toggles such as `PUT /warehouses/{id} {"isActive": false}`.
`isActive=false` is the **soft deactivate** path — no endpoint hard-deletes master data
(AGENTS.md §1, AC of issue #5). An optional `reason` field is accepted and written to the
audit trail.

### Response shapes
```json
// GET /masterdata/warehouses
{ "success": true, "data": [
  { "id": "…", "branchId": "…", "branchCode": "BR-HCM", "branchName": "Ho Chi Minh City Branch",
    "code": "WH-HCM-01", "name": "Tan Binh Main Warehouse", "address": "…", "isActive": true }
], "message": "OK", "timestamp": "…", "traceId": "…" }

// GET /masterdata/accounts
{ "success": true, "data": [
  { "id": "…", "code": "1010", "name": "Cash on Hand", "accountType": "ASSET",
    "normalBalance": "DEBIT", "parentId": null, "isPostable": true, "isActive": true }
] }

// GET /masterdata/taxes
{ "id": "…", "code": "VAT10", "name": "VAT 10%", "rate": 10.0000, "isDefault": true, "isActive": true }
```

## 4. Authorisation (docs/01-domain-overview.md §5)

| Resource | Read | Write (POST/PUT) |
| --- | --- | --- |
| company-settings | authenticated user | `masterdata:coa:manage` or `masterdata:warehouse:manage` |
| branches, departments, warehouses, categories, uoms, taxes | `masterdata:warehouse:manage` \| `masterdata:coa:manage` \| `masterdata:product:read` \| `masterdata:partner:read` | `masterdata:warehouse:manage` |
| accounts | same read rule | `masterdata:coa:manage` |

Every controller method carries `@PreAuthorize`; missing authority → `403 FORBIDDEN` envelope.

## 5. Validation & Errors
- Unique code conflicts (warehouse, category, uom, tax, account, branch, department) → `409 DUPLICATE_RESOURCE`.
- Bean Validation (`@NotBlank`, `@Size`, `@DecimalMin`) → `400 VALIDATION_ERROR` with `details[].field`.
- Unknown id → `404 RESOURCE_NOT_FOUND`.
- `taxes.rate` and all money columns use `BigDecimal` / `NUMERIC(7,4)` / `NUMERIC(19,4)`; default tax
  flag is exclusive (setting a new default clears the previous one).

## 6. Acceptance Tests (Implementation PR)
- Flyway `V3` applies cleanly from an empty database; CoA seed is idempotent (18 accounts, re-run adds none).
- Duplicate warehouse/category/UoM/account code → `409 DUPLICATE_RESOURCE`.
- Soft deactivate keeps the row and flips `isActive` to `false`.
- `sales` user can read warehouses/categories/uoms/taxes but gets `403` on create/update of warehouses.
- Unknown id → `404`; validation errors → `400` with field details.
