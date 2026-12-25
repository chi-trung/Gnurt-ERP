# Design — Departmental Budget Control & Variance Alerts (`#107`)

- **Issue:** `#107`
- **Module:** `accounting`
- **Migration:** `V23__init_budgets.sql`

## 1. Purpose & Formula
Set monthly budgets per `(department_id, account_id, fiscal_period_id)` and monitor real-time utilization:
- `actualAmount` = `SUM(debit - credit)` of posted `journal_lines` in that fiscal period for that expense account.
- `utilizationPct = actualAmount / budgetAmount * 100`.
- Alert status: `< 90%` (`OK`), `90%–100%` (`WARNING`), `> 100%` (`EXCEEDED`).

## 2. Schema (`V23__init_budgets.sql`)
- `department_budgets` (`id`, `fiscal_period_id`, `department_id`, `account_id`, `budget_amount NUMERIC(19,4)`, `warning_threshold_pct NUMERIC(7,4) DEFAULT 90.0000`, `notes`, `version`, audit cols, UNIQUE `(fiscal_period_id, department_id, account_id)`)

## 3. API Endpoints
- `GET /api/v1/accounting/budgets?fiscalPeriodId=...&departmentId=...` (`accounting:report:read`)
- `POST /api/v1/accounting/budgets` / `PUT /api/v1/accounting/budgets/{id}` (`accounting:period:manage`)
- `GET /api/v1/accounting/budgets/vs-actual?fiscalPeriodId=...` (`accounting:report:read`) — returns budgeted, actual, remaining, utilizationPct, status per row.
