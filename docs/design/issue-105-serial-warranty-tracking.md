# Design — Serial Number Tracking & Warranty Lookup (`#105`)

- **Issue:** `#105`
- **Module:** `inventory`
- **Migration:** `V21__init_serial_tracking.sql`

## 1. Purpose & Lifecycle
Track unique serial numbers for B2B IT hardware (laptops, monitors, switches) from receipt to customer delivery and instant warranty verification.
- **State Machine:** `IN_STOCK` → `RESERVED` → `DELIVERED` → `RETURNED` (or `DEFECTIVE`).

## 2. Schema (`V21__init_serial_tracking.sql`)
- `ALTER TABLE products ADD COLUMN is_serialized BOOLEAN NOT NULL DEFAULT FALSE;`
- `ALTER TABLE products ADD COLUMN warranty_months INT NOT NULL DEFAULT 12;`
- `stock_serials` (`id`, `serial_no` UNIQUE, `product_id`, `warehouse_id`, `status`, `grn_id`, `supplier_id`, `do_id`, `customer_id`, `received_date`, `delivered_date`, `warranty_end_date`, `notes`, `version`, audit cols)

## 3. API Endpoints
- `GET /api/v1/inventory/serials?search=...&productId=...&warehouseId=...&status=...` (`inventory:stock:read`)
- `GET /api/v1/inventory/serials/warranty/{serialNo}` (`inventory:stock:read` or `sales:order:read`) — returns full lifecycle & `underWarranty: boolean`, `daysRemaining`.
- `POST /api/v1/inventory/serials/register` (`inventory:grn:write`) — bulk register serials for a product/warehouse/GRN (validates uniqueness, returns `409 DUPLICATE_RESOURCE` on conflict).
- `POST /api/v1/inventory/serials/dispatch` (`inventory:do:confirm`) — marks serials `DELIVERED`, sets `delivered_date` and `warranty_end_date = delivered_date + warranty_months`.
