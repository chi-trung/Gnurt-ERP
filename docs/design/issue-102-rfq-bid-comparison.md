# Design — RFQ & Supplier Bid Comparison Matrix (`#102`)

- **Issue:** `#102`
- **Module:** `purchasing`
- **Migration:** `V18__init_rfq.sql`

## 1. Purpose & Lifecycle
Enable Purchasing Officers to invite 2–5 suppliers for quotes from an `APPROVED` PR, compare bids side-by-side, and convert the winning bid into a Draft PO in 1 click.
- **State Machine:** `DRAFT` → `OPEN` → `AWARDED` (or `CANCELLED`).

## 2. Schema (`V18__init_rfq.sql`)
- `rfqs` (`id`, `rfq_no` unique via `document_sequences`, `pr_id` nullable, `title`, `deadline_date`, `status`, `awarded_bid_id`, `notes`, `version`, audit cols)
- `rfq_lines` (`id`, `rfq_id`, `product_id`, `qty NUMERIC(19,4)`, `uom_code`, `notes`)
- `rfq_bids` (`id`, `rfq_id`, `supplier_id`, `currency`, `lead_time_days INT`, `payment_terms`, `status`, `total_amount NUMERIC(19,4)`, `score NUMERIC(7,4)`, `notes`, audit cols)
- `rfq_bid_lines` (`id`, `bid_id`, `rfq_line_id`, `unit_price NUMERIC(19,4)`, `tax_rate NUMERIC(7,4)`, `line_total NUMERIC(19,4)`)

## 3. API Endpoints
- `GET /api/v1/purchasing/rfqs` / `GET /api/v1/purchasing/rfqs/{id}` (`purchasing:po:read`)
- `POST /api/v1/purchasing/rfqs` (`purchasing:po:write`) — optionally seeded from `prId`
- `POST /api/v1/purchasing/rfqs/{id}/bids` (`purchasing:po:write`) — add/update supplier quote
- `GET /api/v1/purchasing/rfqs/{id}/comparison` (`purchasing:po:read`) — side-by-side matrix highlighting lowest unit price, shortest lead time, and weighted score (`70%` price + `30%` lead time)
- `POST /api/v1/purchasing/rfqs/{id}/award` (`purchasing:po:approve` or `purchasing:po:write`) — `{ bidId, warehouseId }` → marks bid `AWARDED`, creates Draft `PurchaseOrder` atomically, returns created PO ID & number.
