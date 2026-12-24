# UI Design — Issue #16: HRM Employees, Attendance & Leave Requests

- **Issue:** #16
- **API Contract:** `docs/04-api-conventions.md` (`/hrm/*`)
- **Ref:** `docs/05-frontend-spec.md#3-4`

## Rules
- **Employees (`/hrm/employees`):** Directory table with department/branch columns, `StatusIndicator`, and deactivate confirmation.
- **Attendance & Leave (`/hrm/attendance`):** 2-tab workspace:
  1. Daily Attendance log (internal horizontal scroll, `tabular-nums` timestamps).
  2. Leave Requests with **checkbox Bulk Approve / Bulk Reject** (reason required on Reject).
