# Backend Design — Issue #29: Delivery Order, Sales Invoice & Sales Return APIs

- **Issue:** #29
- **Implementation PR:** `features/Implementation_DeliveryInvoiceReturnApi` (cross-linked in PR body)
- **Spec Reference:** `docs/02-business-flows.md#12` (O2C), `#26-27` (state machines), `#3` (posting matrix), `docs/03-database-erd.md#v5`

## 1. Migration `V11__init_sales_delivery_invoice.sql`

> `V10__init_sales.sql` owns quotations and sales orders, so delivery/invoice/return continue at **`V11`**.

| Table | Columns |
| --- | --- |
| `delivery_orders` | `id`, `do_no UNIQUE` (`DO-2026-00001`), `so_id FK`, `customer_id FK`, `warehouse_id FK`, `delivery_date DATE`, `status (DRAFT\|CONFIRMED\|CANCELLED)`, `shipping_address`, `notes`, `confirmed_by`, `confirmed_at`, `version`, audit cols |
| `delivery_order_lines` | `id`, `do_id FK CASCADE`, `so_line_id FK`, `product_id FK`, `delivered_qty NUMERIC(19,4) > 0`, `unit_cost NUMERIC(19,4)` *(stamped with the current MAC at confirmation)*, `UNIQUE(do_id, so_line_id)` |
| `sales_invoices` | `id`, `invoice_no UNIQUE` (`INV-2026-00001`), `customer_id FK`, `so_id FK NULL`, `do_id FK NULL`, `invoice_date DATE`, `due_date DATE`, `status (DRAFT\|POSTED\|PARTIALLY_PAID\|PAID\|CANCELLED)`, `subtotal`, `discount_amount`, `tax_amount`, `total_amount`, `paid_amount DEFAULT 0`, `journal_entry_id`, `version`, audit cols |
| `sales_invoice_lines` | `id`, `invoice_id FK CASCADE`, `product_id NULL`, `description`, `qty`, `unit_price`, `discount_rate`, `tax_rate`, `line_total` |
| `sales_returns` | `id`, `return_no UNIQUE` (`SRN-2026-00001`), `do_id FK`, `customer_id FK`, `warehouse_id FK`, `return_date DATE`, `reason`, `status (DRAFT\|PENDING_APPROVAL\|APPROVED\|RECEIVED\|CANCELLED)`, `approved_by`, `approved_at`, `version`, audit cols |
| `sales_return_lines` | `id`, `return_id FK CASCADE`, `do_line_id FK`, `product_id FK`, `returned_qty NUMERIC(19,4) > 0`, `unit_cost NUMERIC(19,4)` *(original DO unit cost)* |

## 2. Delivery Orders — `/api/v1/inventory/dos`

| Method | Path | Authority |
| --- | --- | --- |
| `GET` | `` | `sales:order:read` \| `inventory:stock:read` |
| `GET` | `/{id}` | same |
| `POST` | `` | `inventory:do:write` |
| `POST` | `/{id}/confirm` | `inventory:do:confirm` |
| `POST` | `/{id}/cancel` | `inventory:do:write` |

```json
// POST body
{ "soId": "…", "deliveryDate": "2026-12-24", "shippingAddress": "…",
  "lines": [ { "soLineId": "…", "deliveredQty": 30 } ] }
```
```json
// response
{ "id": "…", "doNo": "DO-2026-00001", "soId": "…", "soNo": "SO-2026-00001",
  "customerId": "…", "customerName": "Saigon Tech Solutions JSC",
  "warehouseId": "…", "warehouseCode": "WH-HCM-01", "deliveryDate": "2026-12-24",
  "status": "CONFIRMED", "version": 1,
  "lines": [ { "id": "…", "soLineId": "…", "productId": "…", "sku": "SKU-LAP-001",
               "productName": "Dell Latitude 5440", "deliveredQty": 30.0000, "unitCost": 120.0000 } ] }
```

**Confirm rules (single `@Transactional`):**
1. SO must be `APPROVED` or `PARTIALLY_DELIVERED`; per-line quantity must not exceed the
   SO line's remaining undelivered quantity.
2. Lines processed in `productId` order: `InventoryFacade.issueReserved(..., OUT)` decrements
   `on_hand` **and** `reserved`, appends a stock ledger `OUT` row and returns the stamped
   `movingAvgCost` → stored on the DO line.
3. SO line `delivered_qty += qty`, `reserved_qty -= qty`; SO becomes `PARTIALLY_DELIVERED` or
   `DELIVERED`.
4. COGS journal via `AccountingFacade.postEntry`: **DR 5010 COGS / CR 1200 Inventory**
   for `Σ delivered_qty × MAC`, `source_type = DO`.

## 3. Sales Invoices — `/api/v1/sales/invoices`

| Method | Path | Authority |
| --- | --- | --- |
| `GET` | `` / `/{id}` | `sales:order:read` |
| `POST` | `` · `PUT /{id}` | `sales:invoice:write` |
| `POST` | `/{id}/post` | `sales:invoice:post` |
| `POST` | `/{id}/cancel` | `sales:invoice:write` |

Posting (`DRAFT → POSTED`, one transaction) posts via `AccountingFacade`:
**DR 1100 Accounts Receivable** `total`, **CR 4010 Sales Revenue** `subtotal`,
**CR 2110 Output VAT Payable** `tax_amount` (only when `> 0`), `source_type = INVOICE`.
`journal_entry_id` is stored on the invoice; posted invoices are immutable.

## 4. Sales Returns — `/api/v1/sales/returns`

| Method | Path | Authority |
| --- | --- | --- |
| `GET` | `` / `/{id}` | `sales:order:read` |
| `POST` | `` · `PUT /{id}` | `sales:return:write` |
| `POST` | `/{id}/submit` · `/{id}/cancel` | `sales:return:write` |
| `POST` | `/{id}/approve` | `sales:return:approve` |
| `POST` | `/{id}/receive` | `sales:return:write` |

Workflow: `DRAFT → PENDING_APPROVAL → APPROVED → RECEIVED` (+ `CANCELLED` from DRAFT/PENDING).
A return is created against a **CONFIRMED** delivery order; each line references a DO line and
cannot exceed the delivered quantity. A non-empty reason is mandatory.

On `receive` (single `@Transactional`):
1. `InventoryFacade.receive(..., RETURN_IN)` restores stock at the **original DO unit cost**
   (the original MAC is not re-derived) — `stock_ledger` gets a `RETURN_IN` row.
2. COGS reversal journal via `AccountingFacade`: **DR 1200 Inventory / CR 5010 COGS** for
   `Σ returned_qty × original_do_unit_cost`, `source_type = SALES_RETURN`.
3. Credit note (revenue/VAT/AR reversal) is handled by a separate document in a later phase.

## 5. Acceptance Tests (Implementation PR)
- DO confirm on an APPROVED SO: on_hand and reserved both decrease, `OUT` ledger row with the
  current MAC as unit cost, SO becomes `PARTIALLY_DELIVERED` then `DELIVERED`, COGS JE
  DR 5010 / CR 1200 posted.
- Delivering more than the remaining SO quantity → rejected (`400`, no stock movement).
- Sales invoice post → DR 1100 / CR 4010 + CR 2110; posted invoice cannot be edited.
- Sales return receive → stock restored at the original DO unit cost and
  DR 1200 / CR 5010 posted; approve requires `sales:return:approve`.
- RBAC: `sales` can create DO/invoice but cannot confirm deliveries (warehouse only) or post invoices (accountant).
