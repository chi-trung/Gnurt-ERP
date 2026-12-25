# Design — B2B Price Lists & Volume Discounts (`#103`)

- **Issue:** `#103`
- **Module:** `sales` (+ `masterdata` customer tier lookup)
- **Migration:** `V19__init_price_lists.sql`

## 1. Purpose & Rules
Replace manual pricing guesswork with customer-tier price lists (`RETAIL`, `WHOLESALE`, `VIP`) and tiered quantity discounts with effective date windows.
- Overlap guard: reject duplicate active `(price_list_id, product_id, min_qty)` with overlapping `[effective_from, effective_to]` using `409 DUPLICATE_RESOURCE`.

## 2. Schema (`V19__init_price_lists.sql`)
- `ALTER TABLE customers ADD COLUMN price_tier VARCHAR(24) NOT NULL DEFAULT 'RETAIL';`
- `price_lists` (`id`, `code` unique, `name`, `tier`, `currency`, `effective_from`, `effective_to`, `is_active`, `version`, audit cols)
- `price_list_rules` (`id`, `price_list_id`, `product_id`, `min_qty NUMERIC(19,4)`, `unit_price NUMERIC(19,4)`, `discount_rate NUMERIC(7,4)`, `notes`)

## 3. API Endpoints
- `GET /api/v1/sales/price-lists` / `POST /api/v1/sales/price-lists` / `PUT /api/v1/sales/price-lists/{id}` (`sales:order:read` / `sales:order:approve` or `sales:quotation:write`)
- `GET /api/v1/sales/price-lists/resolve?customerId=...&productId=...&qty=...&asOfDate=...` (`sales:order:read`)
  Returns `{ matched: boolean, priceListCode, tier, unitPrice, discountRate, minQty }` (falls back to product `salePrice` with `matched: false`).
