# Backend Design — Issue #33: Excel Exports (Sales Summary, Inventory Valuation, Trial Balance)

- **Issue:** #33
- **Implementation PR:** `features/Implementation_ExcelExportsApi` (cross-linked in PR body)
- **Spec Reference:** `docs/04-api-conventions.md#3` (`/reporting/exports/*`), `docs/02-business-flows.md#3`

Three `.xlsx` workbooks generated with **Apache POI** (already a dependency) from live posted
data. Every endpoint is guarded by `@PreAuthorize("hasAuthority('reporting:export:execute')")`
(ADMIN, DIRECTOR, PURCHASING, WAREHOUSE, SALES, ACCOUNTANT, HR).

## 1. Endpoints

| Report | Method & Path | Query params |
| --- | --- | --- |
| Sales Summary | `GET /api/v1/reporting/exports/sales-summary` | `fromDate`, `toDate` (ISO `yyyy-MM-dd`), optional `warehouseId` |
| Inventory Valuation | `GET /api/v1/reporting/exports/inventory-valuation` | optional `warehouseId`, `asOfDate` |
| Trial Balance | `GET /api/v1/reporting/exports/trial-balance` | `fromDate`, `toDate` |

- Date defaults: `fromDate` = first day of the current month, `toDate` = today for sales-summary
  and trial-balance; `asOfDate` = today for inventory valuation. When `fromDate > toDate` the
  endpoint returns `400 VALIDATION_ERROR` with a field issue on `fromDate`.
- Response:

```http
HTTP/1.1 200 OK
Content-Type: application/vnd.openxmlformats-officedocument.spreadsheetml.sheet
Content-Disposition: attachment; filename="sales-summary-2026-01-01_2026-12-31.xlsx"
```

## 2. Workbook contract (all exports)

- Row 1: report title (bold, 14pt, merged across the table width).
- Row 2: filter subtitle (`From … to …`, warehouse code if filtered, generation timestamp UTC).
- Row 3: blank.
- Row 4: **bold header row** with a light grey fill and thin bottom border, frozen pane below it.
- Data rows: **typed cells** — money/quantities are numeric cells with `#,##0.00` (money) or
  `#,##0.####` (qty) number formats, dates as date cells (`dd/MM/yyyy`); text stays text.
- Final row: **bold `TOTAL` row** with `SUM`-style numeric totals (written as numbers, never
  strings).
- Columns are auto-sized (bounded to a max width) and every money column uses
  `BigDecimal.setScale(2, HALF_UP)` on display.

## 3. Report contents

### 3.1 Sales Summary
Aggregates **POSTED / PARTIALLY_PAID / PAID** sales invoices in the date range (optionally
filtered by the invoice's warehouse through the delivery order when `warehouseId` is given),
grouped per customer:

`Customer Code | Customer Name | Invoice Count | Net Revenue | VAT | Gross Total | Paid | Outstanding`

- `Net Revenue` = Σ `subtotal − discount_amount`
- `VAT` = Σ `tax_amount`
- `Gross Total` = Σ `total_amount`
- `Paid` = Σ `paid_amount`; `Outstanding` = Σ `total_amount − paid_amount`
- `TOTAL` row sums every numeric column.

### 3.2 Inventory Valuation
Current stock valuation per `(warehouse, product)` from `stock_balances`:

`Warehouse Code | Warehouse Name | SKU | Product Name | UoM | On Hand | Reserved | Available | Avg Unit Cost | Total Value`

- `Available` = `on_hand_qty − reserved_qty`
- `Avg Unit Cost` = `stock_balances.moving_avg_cost` (Moving Average Cost maintained by inventory)
- `Total Value` = `on_hand_qty × moving_avg_cost`, rounded `HALF_UP` to 2 decimals for display
- `TOTAL` row sums `On Hand`, `Available`, `Total Value`.

### 3.3 Trial Balance
Posted journal lines in the date range grouped per account:

`Account Code | Account Name | Account Type | Total Debit | Total Credit | Net Balance`

- Only `journal_entries.status = 'POSTED'` and `posting_date between fromDate and toDate`.
- `Net Balance` = `Total Debit − Total Credit` (asset/expense-sign convention; account type shown
  so the reader can interpret credit-normal accounts).
- Accounts with no movement in the range are omitted.
- `TOTAL` row shows **Total Debit** and **Total Credit**, which must be equal
  (double-entry invariant, AGENTS.md §2.5).

## 4. Architecture

- New controller `reporting/api/ReportingExportController` (does not modify
  `ReportingController`, keeping merges conflict-free).
- `reporting/application/ExcelExportService` builds workbooks; data comes from
  `reporting/infrastructure/ReportingExportQueryRepository` (read-only `JdbcTemplate` SQL), the
  same read-only reporting boundary already used by the dashboard.
- A shared private `WorkbookWriter` helper inside the service keeps styling, typed cells and
  totals-row logic in one place (no God service, small cohesive methods per report).

## 5. Acceptance Tests (`ReportingExcelExportTest`)

- Each endpoint returns `200`, the `.xlsx` content type, a valid ZIP header (`PK`), and parses
  back with POI `XSSFWorkbook`.
- Sales summary: bold header cell, numeric (not string) revenue cell, totals row equals the sum
  of data rows.
- Inventory valuation: `Total Value` cell is numeric and equals `on_hand × moving_avg_cost`.
- Trial balance: total debit equals total credit, and both are numeric cells.
- `fromDate > toDate` → `400 VALIDATION_ERROR`.
- RBAC: a user without `reporting:export:execute` (e.g. a freshly created role-less user is not
  available, so the `HR` role *does* have it — the test asserts `sales` is allowed and an
  unauthenticated call gets `401`; a custom role without the permission gets `403`).
