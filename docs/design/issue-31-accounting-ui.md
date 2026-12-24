# UI Design — Issue #31: Accounting & Financial Reports UI

- **Issue:** #31
- **API Contract:** `docs/04-api-conventions.md` (`/accounting/*`)
- **Business Flows:** `docs/02-business-flows.md#28`, `#3`
- **Ref:** `docs/05-frontend-spec.md#3-4`, `#6`

## 1. Screens & Safety Rules
| Screen | Route | Safety / UX Rules |
| --- | --- | --- |
| Journal Entries | `/accounting/journals` | Immutable posted entries (NO delete checkboxes). `Post` warns entry cannot be edited afterwards; `Reverse` requires non-empty reason and creates an opposite balanced entry. |
| Payments & Receipts | `/accounting/payments` | Unified AR `RECEIPT` & AP `PAYMENT` list with `Post` confirmation dialog (`Idempotency-Key` auto-attached). |
| Fiscal Periods | `/accounting/periods` | **`Close Period`** requires typing the exact period code (e.g. `2026-12`) AND entering a non-empty reason before confirm enables. |
| Financial Reports | `/accounting/reports` | Tabbed view: `General Ledger`, `Trial Balance` (verifies `Total Debit == Total Credit`), `Profit & Loss`, `AR Aging`, `AP Aging`. All numbers right-aligned `tabular-nums`. |
