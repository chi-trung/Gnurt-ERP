# Design — Auto-Reorder Scanner & Draft PR Suggestions (`#104`)

- **Issue:** `#104`
- **Module:** `inventory` + `purchasing` facade
- **Migration:** `V20__init_reorder_suggestions.sql`

## 1. Purpose & Formula
Automatically identify SKUs across warehouses where net future availability falls below `min_stock_level` and generate grouped Draft PR suggestions.
- Formula: `netAvailable = available_qty + incoming_po_qty`
- If `netAvailable < min_stock_level`, suggest `suggestedQty = max(min_stock_level * 2 - netAvailable, min_stock_level)` (or `max_stock_level - netAvailable` if configured).

## 2. Schema (`V20__init_reorder_suggestions.sql`)
- `ALTER TABLE products ADD COLUMN max_stock_level NUMERIC(19,4);`
- `ALTER TABLE products ADD COLUMN preferred_supplier_id UUID;`
- `reorder_suggestions` (`id`, `warehouse_id`, `product_id`, `preferred_supplier_id`, `available_qty NUMERIC(19,4)`, `incoming_po_qty NUMERIC(19,4)`, `min_stock_level NUMERIC(19,4)`, `suggested_qty NUMERIC(19,4)`, `status VARCHAR(24)` [`OPEN`, `CONVERTED`, `DISMISSED`], `generated_pr_id`, `created_at`, `updated_at`)

## 3. API Endpoints
- `GET /api/v1/inventory/reorder-suggestions?status=OPEN` (`inventory:stock:read`)
- `POST /api/v1/inventory/reorder-suggestions/scan` (`inventory:stock:read` or `purchasing:pr:write`) — refreshes open suggestions idempotently (no duplicate open rows for same `(warehouse_id, product_id)`).
- `POST /api/v1/inventory/reorder-suggestions/generate-pr` (`purchasing:pr:write`) — `{ suggestionIds: [...] }` → atomically creates Draft PRs grouped by branch/supplier and marks suggestions `CONVERTED`.
- `POST /api/v1/inventory/reorder-suggestions/{id}/dismiss` (`purchasing:pr:write`)
