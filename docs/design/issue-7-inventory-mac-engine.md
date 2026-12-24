# Backend Design — Issue #7: Inventory Engine, Stock Ledger & MAC Costing

- **Issue:** #7
- **Migration:** Next available Flyway version after Phase 1 Identity/MasterData (e.g. `V4__init_inventory.sql` — verify against `main`).
- **Ref:** `docs/02-business-flows.md#13`, `docs/03-database-erd.md#v3`, `AGENTS.md#2`

## 1. Module Boundary (`com.gnurt.erp.modules.inventory`)
- **Public Facade (`api/InventoryFacade.java`):** ONLY entry point callable by `purchasing` and `sales`.
  - `receiveStock(warehouseId, productId, qty, unitCost, refType, refId, refNo, date)`
  - `reserveStock(warehouseId, productId, qty)`
  - `releaseReservation(warehouseId, productId, qty)`
  - `issueReservedStock(warehouseId, productId, qty, refType, refId, refNo, date)` → returns stamped `movingAvgCost`
- **Acyclic rule:** `inventory` MUST NOT depend on `purchasing` or `sales`.

## 2. Concurrency & Invariants
- DB constraints: `CHECK (on_hand_qty >= 0)`, `CHECK (reserved_qty >= 0)`, `CHECK (on_hand_qty >= reserved_qty)`.
- Pessimistic locking: always acquire `SELECT ... FOR UPDATE` on `stock_balances` **sorted by `(warehouse_id ASC, product_id ASC)`** to prevent deadlocks.
- Moving Average Cost (`BigDecimal`, scale `4`, `RoundingMode.HALF_UP`):
  - On `IN`: `newAvg = (oldQty * oldAvg + inQty * inCost) / (oldQty + inQty)`.
  - On `OUT`: NEVER changes `moving_avg_cost`.
- `stock_ledger` is strictly append-only.
