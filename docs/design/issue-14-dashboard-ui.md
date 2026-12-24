# UI Design — Issue #14: Executive KPI Dashboard

- **Issue:** #14
- **API Contract:** `docs/04-api-conventions.md` (`GET /reporting/dashboard/summary`)
- **Ref:** `docs/05-frontend-spec.md#5`

## Rules
- **Zero hardcoded mock numbers.** Every KPI card, alert table, and summary figure pulls directly from `/reporting/dashboard/summary`.
- Balanced grid: `grid-cols-2 lg:grid-cols-4` equal-height flat hairline panels, `tabular-nums`, single brand accent (`#1e3a5f`).
- Handles Loading skeleton, Empty state, and Error banner with `traceId` + Retry.
- Links low-stock items to `/inventory/balances` and overdue invoices to `/sales/invoices`.
