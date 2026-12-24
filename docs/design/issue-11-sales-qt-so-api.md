# Backend Design — Issue #11: Sales (QT & SO) APIs with Reservation

- **Issue:** #11
- **Ref:** `docs/02-business-flows.md#12`, `#24-25`, `docs/03-database-erd.md#v5`

## 1. Approval Side Effects (Single `@Transactional`)
When approving a `SalesOrder`:
1. Check credit limit: `(current_ar_balance + so.total_amount) <= customer.credit_limit`; else throw `CREDIT_LIMIT_EXCEEDED` (`422`).
2. Call `InventoryFacade.reserveStock(...)` sorted by `(warehouse_id, product_id)`; if insufficient available stock, throw `INSUFFICIENT_STOCK` (`422`) and roll back.
3. Transition status `PENDING_APPROVAL` → `APPROVED`, record `approved_by` / `approved_at`, emit `AuditLogEvent`.

## 2. Cancel & Field Visibility
- Cancelling an `APPROVED` SO with zero confirmed DOs calls `InventoryFacade.releaseReservation(...)`.
- `SALES` role DTOs MUST omit `cost_price`, `moving_avg_cost`, and `gross_margin`.
