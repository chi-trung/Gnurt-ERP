# UI Design — Issue #32: Unified Approvals Inbox

- **Issue:** #32
- **API Contract:** `docs/04-api-conventions.md`
- **Ref:** `docs/05-frontend-spec.md#4`

## Rules
- Aggregates pending `PR`, `PO`, `SO`, `Stock Adjustment`, `Sales Return`, and `Leave Request` items filtered by user permission.
- **Checkboxes enabled:** `BulkActionBar` displays selected count, eligible/skipped counts, and caps batches at `50` items.
- **Bulk Reject** requires a non-empty reason (`min 5 chars`) via `ConfirmActionDialog`.
- Shows per-item outcome summary (`X succeeded, Y failed`) after batch execution.
