# Backend Design — Issue #28: Financial Reports APIs (General Ledger, Trial Balance, P&L, AR/AP Aging)

- **Issue:** #28
- **Implementation PR:** `features/Implementation_FinancialReportsApi` (cross-linked in PR body)
- **Spec Reference:** `docs/04-api-conventions.md#3` (`/accounting/reports/*`), `docs/02-business-flows.md#3`

Every report is computed from **posted** journal lines and live invoice/bill balances — no
hardcoded numbers. All endpoints require `accounting:report:read` (ADMIN, DIRECTOR, ACCOUNTANT).

## 1. `GET /api/v1/accounting/reports/trial-balance` (existing, unchanged)
Returns one row per account with posted movements: `{ id, accountCode, accountName, accountType,
totalDebit, totalCredit }`. Total debits always equal total credits.

## 2. `GET /api/v1/accounting/reports/general-ledger`
Query params: `accountId` (optional), `fromDate`, `toDate` (ISO dates, optional).
Returns `List<GeneralLedgerRow>` ordered by posting date then entry number, with a running
balance per account:

```json
{ "entryId": "…", "entryNo": "JE-2026-00004", "postingDate": "2026-12-24",
  "accountId": "…", "accountCode": "1200", "accountName": "Inventory",
  "description": "Goods receipt GRN-2026-00001", "debit": 6000.0000, "credit": 0.0000,
  "runningBalance": 6000.0000 }
```
Only `POSTED` entries are included. `runningBalance = Σ debit − Σ credit` up to and including
that line.

## 3. `GET /api/v1/accounting/reports/profit-and-loss`
Query params: `fromDate`, `toDate` (defaults: first/last day of the current month).
```json
{ "revenue": 1500.0000, "salesReturns": 0.0000, "cogs": 400.0000,
  "grossProfit": 1100.0000, "operatingExpenses": 0.0000, "netProfit": 1100.0000 }
```
Formulas (posted entries only, within the date range):
- `revenue` = credit − debit on **4010 Sales Revenue**
- `salesReturns` = debit − credit on **4020 Sales Returns & Allowances**
- `cogs` = debit − credit on **5010 Cost of Goods Sold**
- `operatingExpenses` = debit − credit on every other `EXPENSE` account (5020, 5110, 5190)
- `grossProfit = revenue − salesReturns − cogs`; `netProfit = grossProfit − operatingExpenses`

## 4. `GET /api/v1/accounting/reports/ar-aging` and `/ap-aging`
`ar-aging` buckets outstanding **sales invoices** (`POSTED` / `PARTIALLY_PAID`) by days past due;
`ap-aging` does the same for **supplier bills**. Rows are grouped per partner and sorted by total
descending:

```json
{ "id": "customer-uuid", "partnerCode": "CUS-001", "partnerName": "Saigon Tech Solutions JSC",
  "current": 1000.0000, "days1To30": 500.0000, "days31To60": 0.0000,
  "days61To90": 0.0000, "days90Plus": 0.0000, "total": 1500.0000 }
```
Buckets: `current` (`due_date >= today`), `days1To30` (1–30 days overdue), `days31To60`,
`days61To90`, `days90Plus`. The outstanding amount is `total_amount − paid_amount`.

## 5. Module boundary
Aging reads invoice/bill state through `SalesFacade.findOpenReceivables()` and
`PurchasingFacade.findOpenPayables()` — accounting never imports those modules' repositories
or entities. Partner code/name resolution uses `MasterDataFacade.findCustomers/findSuppliers`.

## 6. Acceptance Tests
- Trial balance debits equal credits after multiple automated postings.
- General ledger for an account returns a chronological running balance and honours the date filter.
- P&L reflects revenue − COGS = gross profit and subtracts operating expenses from a payroll-style expense entry.
- AR aging buckets a not-yet-due invoice into `current` and an overdue invoice into `days1To30`;
  AP aging mirrors it for supplier bills.
- `sales` gets `403 FORBIDDEN` on every report endpoint.
