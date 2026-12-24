# UI Design — Issue #36: Monthly Payroll Run UI

- **Issue:** #36
- **API Contract:** `docs/04-api-conventions.md` (`/hrm/payroll-runs`)
- **Business Flows:** `docs/02-business-flows.md#14`, `#3`

## Rules
- Workflow: `DRAFT -> APPROVED -> POSTED -> PAID`.
- **Every state transition opens `ConfirmActionDialog`:**
  - `Approve`: locks headcount and net totals.
  - `Post`: warns balanced GL entry `DR 5110 Salaries Expense / CR 2210 Salaries Payable` is immutable.
  - `Pay`: warns GL entry `DR 2210 Salaries Payable / CR 1020 Bank Account` executes immediately.
