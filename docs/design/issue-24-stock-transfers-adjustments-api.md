# Backend Design — Issue #24: Stock Transfers & Stock Adjustments APIs with Approval Workflow

- **Issue:** #24
- **Implementation PR:** `features/Implementation_StockTransfersAdjustmentsApi` (cross-linked in PR body)
- **Spec Reference:** `docs/02-business-flows.md#13` + `#28` (state machines), `docs/03-database-erd.md#v3`, `docs/04-api-conventions.md#3`

## 1. Migration `V6__init_inventory_transfers_adjustments.sql`

> `V5__init_inventory.sql` (issue #7) owns `stock_balances` and `stock_ledger`, so this
> migration continues at **`V6`**.

| Table | Columns |
| --- | --- |
| `stock_transfers` | `id`, `transfer_no UNIQUE` (`TRF-2026-00001`), `from_warehouse_id FK`, `to_warehouse_id FK`, `transfer_date DATE`, `status (DRAFT\|COMPLETED\|CANCELLED)`, `notes`, `version`, audit cols |
| `stock_transfer_lines` | `id`, `transfer_id FK ON DELETE CASCADE`, `product_id FK`, `qty NUMERIC(19,4)`, `unit_cost NUMERIC(19,4)` (stamped at completion) |
| `stock_adjustments` | `id`, `adjustment_no UNIQUE` (`ADJ-2026-00001`), `warehouse_id FK`, `adjustment_date DATE`, `reason`, `status (DRAFT\|PENDING_APPROVAL\|APPROVED\|REJECTED\|CANCELLED)`, `approved_by`, `approved_at`, `version`, audit cols |
| `stock_adjustment_lines` | `id`, `adjustment_id FK ON DELETE CASCADE`, `product_id FK`, `system_qty NUMERIC(19,4)`, `counted_qty NUMERIC(19,4)`, `variance_qty NUMERIC(19,4)`, `unit_cost NUMERIC(19,4)` |

Constraints: `CHECK qty > 0` on transfer lines, `CHECK from_warehouse_id <> to_warehouse_id`,
`CHECK counted_qty >= 0`, `CHECK length(trim(reason)) > 0` on adjustments (**reason is mandatory**).

## 2. Stock Transfers — `/api/v1/inventory/transfers`

| Method | Path | Authority | Behaviour |
| --- | --- | --- | --- |
| `GET` | `` | `inventory:stock:read` | paginated list (`page`, `size`, `search`, `status`, `warehouseId`) |
| `GET` | `/{id}` | `inventory:stock:read` | header + lines |
| `POST` | `` | `inventory:transfer:write` | create `DRAFT`, number from `DocumentSequenceService(STOCK_TRANSFER)` |
| `PUT` | `/{id}` | `inventory:transfer:write` | replace lines — only while `DRAFT` |
| `POST` | `/{id}/complete` | `inventory:transfer:write` | `DRAFT → COMPLETED` (moves stock, see below) |
| `POST` | `/{id}/cancel` | `inventory:transfer:write` | `DRAFT → CANCELLED` |

Request (`POST`/`PUT`):
```json
{
  "fromWarehouseId": "…", "toWarehouseId": "…",
  "transferDate": "2026-12-24", "notes": "Rebalance stock to Hanoi",
  "lines": [ { "productId": "…", "qty": 10 } ]
}
```
Response:
```json
{ "id": "…", "transferNo": "TRF-2026-00001", "fromWarehouseId": "…", "fromWarehouseCode": "WH-HCM-01",
  "toWarehouseId": "…", "toWarehouseCode": "WH-HN-01", "transferDate": "2026-12-24",
  "status": "COMPLETED", "notes": "…", "version": 1,
  "lines": [ { "productId": "…", "sku": "SKU-LAP-001", "productName": "Dell Latitude 5440",
               "qty": 10, "unitCost": 120.0000 } ] }
```
`unitCost` is **stamped at completion** from the source warehouse MAC and omitted in JSON for callers without `inventory:cost:read`.

### Completion rules (single `@Transactional` boundary)
1. Lines are sorted by `productId`; the affected balance rows are locked with
   `SELECT ... FOR UPDATE` in `(warehouse_id ASC, product_id ASC)` order (deadlock-free).
2. For each line: `TRANSFER_OUT` from the source at the **source MAC** (on_hand −= qty) and
   `TRANSFER_IN` into the destination at **the same unit cost** (destination MAC recalculated
   with `(oldQty*oldAvg + qty*unitCost) / (oldQty + qty)`).
3. Total company inventory value is unchanged; no P&L impact.
4. Insufficient source stock → `422 INSUFFICIENT_STOCK` and nothing is moved.
5. Illegal transitions → `400 INVALID_STATE_TRANSITION`.

## 3. Stock Adjustments — `/api/v1/inventory/adjustments`

| Method | Path | Authority | Behaviour |
| --- | --- | --- | --- |
| `GET` | `` | `inventory:stock:read` | paginated list (`search`, `status`, `warehouseId`) |
| `GET` | `/{id}` | `inventory:stock:read` | header + lines |
| `POST` | `` | `inventory:adjustment:write` | create `DRAFT` with counted quantities — **reason required** |
| `PUT` | `/{id}` | `inventory:adjustment:write` | replace lines — only while `DRAFT` |
| `POST` | `/{id}/submit` | `inventory:adjustment:write` | `DRAFT → PENDING_APPROVAL` |
| `POST` | `/{id}/approve` | `inventory:adjustment:approve` | `PENDING_APPROVAL → APPROVED` + post movements + publish GL instruction |
| `POST` | `/{id}/reject` | `inventory:adjustment:approve` | `PENDING_APPROVAL → REJECTED`, **reason required** |
| `POST` | `/{id}/cancel` | `inventory:adjustment:write` | `DRAFT`/`PENDING_APPROVAL → CANCELLED` |

Request:
```json
{ "warehouseId": "…", "adjustmentDate": "2026-12-24",
  "reason": "Quarterly stock count — 12/2026",
  "lines": [ { "productId": "…", "countedQty": 8 } ] }
```
`systemQty` and `varianceQty = countedQty − systemQty` are computed by the server from the
current on-hand quantity at submit time (so the approver sees the real variance).

Approval rules (single `@Transactional` boundary):
- `variance > 0` (surplus): `ADJ_IN` at the current MAC (or `0` when there is no stock yet),
  journal instruction **DR 1200 Inventory / CR 5030 Inventory Adjustment Gain**.
- `variance < 0` (shortage): `ADJ_OUT` at current MAC, journal instruction
  **DR 5020 Inventory Adjustment Loss / CR 1200 Inventory**.
- `variance = 0`: no movement, line recorded only.
- The GL instruction is published as an `ApplicationEvent` (`StockAdjustmentApprovedEvent`)
  carrying account codes (`1200`, `5020`, `5030`) and amounts; the accounting module
  (issue #10) turns it into a posted journal entry through `AccountingFacade`. Until #10 lands
  the event is recorded by an inventory-side listener (no fake journal rows).
- Illegal transitions → `400 INVALID_STATE_TRANSITION`; empty/blank reason → `400 VALIDATION_ERROR`
  with `details[].field = "reason"`.

## 4. Authorisation (docs/01-domain-overview.md §5)
- `inventory:transfer:write`, `inventory:adjustment:write` → ADMIN, WAREHOUSE.
- `inventory:adjustment:approve` → ADMIN, DIRECTOR, ACCOUNTANT.
- `inventory:stock:read` → all operational roles; lists hide cost fields without `inventory:cost:read`.
- Every controller method carries `@PreAuthorize`; missing authority → `403 FORBIDDEN` envelope.

## 5. Acceptance Tests (Implementation PR)
- Completing a transfer moves qty WH-A → WH-B: WH-A logs `TRANSFER_OUT` at WH-A MAC, WH-B logs
  `TRANSFER_IN` at the same cost, WH-B MAC recalculates, **total inventory value stays equal**.
- Completing a transfer with insufficient source stock → `422 INSUFFICIENT_STOCK`, no ledger rows, transfer stays `DRAFT`.
- Approval of a shortage adjustment posts `ADJ_OUT` and emits a GL instruction DR 5020 / CR 1200
  for `abs(variance) * MAC`; surplus emits DR 1200 / CR 5030.
- Adjustment without a reason → `400 VALIDATION_ERROR`; illegal state transitions → `400 INVALID_STATE_TRANSITION`.
- `warehouse` can submit but gets `403` on approve; `director` can approve.
- Data matrix for the module stays free of cross-module repository/entity imports (uses `InventoryFacade` internally + `MasterDataFacade` for names).
