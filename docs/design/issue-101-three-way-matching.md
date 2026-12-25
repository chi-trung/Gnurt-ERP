# Design — 3-Way Matching Engine (PO vs GRN vs Supplier Bill) (`#101`)

- **Issue:** `#101`
- **Module:** `purchasing` (+ `masterdata` tolerance setting)
- **Migration:** `V16__init_three_way_matching.sql`

## 1. Purpose & Invariants
Prevent overpaying suppliers or absorbing unapproved price increases by validating every `SupplierBill` linked to a `PurchaseOrder` against:
1. **Quantity Check:** `billedQty <= receivedQty - previouslyBilledQty` (from confirmed `GRN`s for the same PO line).
2. **Price Variance Check:** `|billUnitPrice - poUnitPrice| / poUnitPrice <= priceTolerancePct` (default `2.0000%`, stored on `company_settings.three_way_price_tolerance_pct`).
3. **Exact Arithmetic:** All ratios & deltas use `BigDecimal` (`NUMERIC(19, 4)` / `NUMERIC(7, 4)`, `RoundingMode.HALF_UP`).
4. **Override Governance:** Posting a mismatched bill returns `422 THREE_WAY_MATCH_FAILED` with line-level variance details unless a user with `purchasing:bill:override` (e.g., `DIRECTOR` / `ADMIN`) supplies `overrideMismatch = true` and a non-empty `overrideReason`, recorded immutably in `audit_logs`.

## 2. Schema (`V16__init_three_way_matching.sql`)
- `ALTER TABLE company_settings ADD COLUMN three_way_price_tolerance_pct NUMERIC(7,4) NOT NULL DEFAULT 2.0000;`
- `ALTER TABLE supplier_bills ADD COLUMN match_status VARCHAR(24) NOT NULL DEFAULT 'UNMATCHED';` (`MATCHED`, `QTY_VARIANCE`, `PRICE_VARIANCE`, `BOTH_VARIANCE`, `OVERRIDDEN`, `UNMATCHED`)
- `ALTER TABLE supplier_bills ADD COLUMN match_override_reason TEXT;`
- `ALTER TABLE supplier_bills ADD COLUMN match_override_by UUID;`
- `ALTER TABLE supplier_bills ADD COLUMN match_override_at TIMESTAMPTZ;`

## 3. API Endpoints
- `GET /api/v1/purchasing/bills/{id}/three-way-match` (`purchasing:bill:read` or `purchasing:bill:write`)
  Returns `{ billId, billNo, poNo, tolerancePct, overallStatus, lines: [{ lineNo, productId, sku, productName, poQty, poUnitPrice, grnReceivedQty, previouslyBilledQty, billQty, billUnitPrice, qtyVariance, priceVariancePct, lineStatus }] }`
- `POST /api/v1/purchasing/bills/{id}/post` — extended optional body `{ overrideMismatch?: boolean, overrideReason?: string }`.
  - Runs 3-way match before posting JE `DR 2020 + DR 1310 / CR 2010`.
  - Blocks with `422 THREE_WAY_MATCH_FAILED` if mismatched and no valid override.

## 4. UI Design
- Supplier Bill list displays dot+text `matchStatus` indicator.
- Clicking **Inspect 3-Way Match** opens a crisp `SlideOverDrawer` showing line-by-line PO vs GRN vs Bill comparison table, variance % deltas, and Director override confirm dialog (requires non-empty reason).
