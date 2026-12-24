# Backend Design — Issue #8: Purchasing (PR & PO) APIs

- **Issue:** #8
- **Ref:** `docs/02-business-flows.md#11`, `#21-22`, `docs/03-database-erd.md#v4`

## 1. State Machines (Enforced on Domain Entities)
- **PR:** `DRAFT` → `PENDING_APPROVAL` → `APPROVED` → `CONVERTED_TO_PO` (or `REJECTED` / `CANCELLED`).
- **PO:** `DRAFT` → `PENDING_APPROVAL` → `APPROVED` → `PARTIALLY_RECEIVED` → `RECEIVED` → `CLOSED` (or `REJECTED` / `CANCELLED`).
- **Guards:**
  - Cannot edit PO unless `DRAFT` or `REJECTED`.
  - Cannot cancel PO once any `GRN` is `CONFIRMED` (`INVALID_STATE_TRANSITION`).
  - `Reject` and `Cancel` require a non-empty `reason` published via `AuditLogEvent`.

## 2. Precision & Locking
- All prices, discounts, tax rates, and totals use `BigDecimal` (`NUMERIC(19,4)`, rates `NUMERIC(7,4)`).
- `@Version` optimistic locking on headers returns HTTP `409 OPTIMISTIC_LOCK_CONFLICT`.
