# Backend Design — Issue #25: Goods Receipt Note (GRN) & Supplier Bill APIs with GRNI Clearing

- **Issue:** #25
- **Implementation PR:** `features/Implementation_GrnSupplierBillApi` (cross-linked in PR body)
- **Spec Reference:** `docs/02-business-flows.md#11` (P2P), `#23` (posting matrix), `docs/03-database-erd.md#v4`

## 1. Migration `V9__init_purchasing_grn_bill.sql`

> `V8__init_purchasing.sql` owns PR/PO tables, so GRN + bills continue at **`V9`**.

| Table | Columns |
| --- | --- |
| `goods_receipt_notes` | `id`, `grn_no UNIQUE` (`GRN-2026-00001`), `po_id FK`, `supplier_id FK`, `warehouse_id FK`, `receipt_date DATE`, `status (DRAFT\|CONFIRMED\|CANCELLED)`, `notes`, `confirmed_by`, `confirmed_at`, `version`, audit cols |
| `goods_receipt_note_lines` | `id`, `grn_id FK CASCADE`, `po_line_id FK`, `product_id FK`, `received_qty NUMERIC(19,4)` (`CHECK > 0`), `unit_cost NUMERIC(19,4)` (from the PO line price), `UNIQUE(grn_id, po_line_id)` |
| `supplier_bills` | `id`, `bill_no UNIQUE` (`BILL-2026-00001`), `supplier_invoice_ref`, `supplier_id FK`, `po_id FK NULL`, `grn_id FK NULL`, `bill_date DATE`, `due_date DATE`, `status (DRAFT\|POSTED\|PARTIALLY_PAID\|PAID\|CANCELLED)`, `subtotal`, `tax_amount`, `total_amount`, `paid_amount DEFAULT 0`, `journal_entry_id FK NULL`, `version`, audit cols |
| `supplier_bill_lines` | `id`, `bill_id FK CASCADE`, `product_id NULL`, `description`, `qty NUMERIC(19,4)`, `unit_price NUMERIC(19,4)`, `tax_rate NUMERIC(7,4)`, `line_total NUMERIC(19,4)` |

## 2. Goods Receipt Note — `/api/v1/inventory/grns`

| Method | Path | Authority | Behaviour |
| --- | --- | --- | --- |
| `GET` | `` | `inventory:stock:read` | paginated list (`page`, `size`, `search`, `status`, `poId`) |
| `GET` | `/{id}` | `inventory:stock:read` | header + lines |
| `POST` | `` | `inventory:grn:write` | create DRAFT against an APPROVED / PARTIALLY_RECEIVED PO (`GRN-YYYY-00001`) |
| `PUT` | `/{id}` | `inventory:grn:write` | update DRAFT (replace lines, re-validate remaining qty) |
| `POST` | `/{id}/confirm` | `inventory:grn:confirm` | `DRAFT → CONFIRMED` — moves stock + MAC + posts the GRNI journal entry |
| `POST` | `/{id}/cancel` | `inventory:grn:write` | `DRAFT → CANCELLED` |

Request:
```json
{ "poId": "…", "receiptDate": "2026-12-24", "notes": "Partial delivery 60/100",
  "lines": [ { "poLineId": "…", "receivedQty": 60 } ] }
```
Response:
```json
{ "id": "…", "grnNo": "GRN-2026-00001", "poId": "…", "poNo": "PO-2026-00001",
  "supplierId": "…", "supplierName": "Dell Technologies Vietnam",
  "warehouseId": "…", "warehouseCode": "WH-HCM-01",
  "receiptDate": "2026-12-24", "status": "CONFIRMED", "version": 1,
  "lines": [ { "id": "…", "poLineId": "…", "productId": "…", "sku": "SKU-LAP-001",
               "productName": "Dell Latitude 5440", "receivedQty": 60.0000, "unitCost": 18500000.0000 } ] }
```

### Confirmation rules (single `@Transactional` boundary)
1. Each line is validated against its PO line: `received_qty + new_qty <= ordered_qty`, otherwise
   **`OVER_RECEIVING_NOT_ALLOWED` (422)** — also enforced at create/update time.
2. Lines are processed sorted by `productId`; for each line:
   `InventoryFacade.receive(warehouse, product, qty, po_line_unit_price, IN, "GRN", grnId, grnNo, receiptDate)`.
   This atomically increments `stock_balances.on_hand`, recalculates **Moving Average Cost**
   and appends the immutable `stock_ledger` row (`IN`).
3. PO lines accumulate `received_qty`; the PO status becomes `PARTIALLY_RECEIVED` after a partial
   receipt and `RECEIVED` once every line is fully received (e.g. 60 then 40 of 100).
4. `AccountingFacade.postEntry` posts the GRNI clearing entry:
   **DR 1200 Inventory / CR 2020 GRNI Clearing** for `Σ received_qty × po_unit_cost`,
   with `source_type = GRN`, `source_id = grn.id`, `source_no = grn_no`.
5. Any failure (over-receiving, insufficient period, etc.) rolls the whole transaction back.

## 3. Supplier Bill — `/api/v1/purchasing/bills`

| Method | Path | Authority | Behaviour |
| --- | --- | --- | --- |
| `GET` | `` | `purchasing:po:read` \| `purchasing:bill:write` \| `purchasing:bill:post` | paginated list (`search`, `status`, `supplierId`) |
| `GET` | `/{id}` | same | header + lines |
| `POST` | `` | `purchasing:bill:write` | create DRAFT (`BILL-YYYY-00001`) |
| `PUT` | `/{id}` | `purchasing:bill:write` | update DRAFT (lines + totals) |
| `POST` | `/{id}/post` | `purchasing:bill:post` | `DRAFT → POSTED` — posts the AP/VAT/GRNI journal entry |
| `POST` | `/{id}/cancel` | `purchasing:bill:write` | `DRAFT → CANCELLED` |

Request:
```json
{ "supplierInvoiceRef": "DELL-INV-8891", "supplierId": "…", "poId": "…", "grnId": "…",
  "billDate": "2026-12-24", "dueDate": "2027-01-23",
  "lines": [ { "productId": "…", "description": "Dell Latitude 5440", "qty": 100,
               "unitPrice": 18500000, "taxRate": 10 } ] }
```
Line and header math (`BigDecimal`, `NUMERIC(19,4)`, HALF_UP):
`net = qty × unitPrice`; `tax = net × taxRate / 100`; `lineTotal = net + tax`;
`subtotal = Σ net`; `taxAmount = Σ tax`; `totalAmount = subtotal + taxAmount`.

### Posting rules (single `@Transactional` boundary)
- `AccountingFacade.postEntry` with `source_type = BILL`:
  **DR 2020 GRNI Clearing** `subtotal`, **DR 1310 Input VAT Receivable** `taxAmount` (when > 0),
  **CR 2010 Accounts Payable** `totalAmount`.
- Posting stores `journal_entry_id` on the bill and transitions `DRAFT → POSTED`; posted bills
  are immutable (edits → `INVALID_STATE_TRANSITION`).
- Posting inside a `CLOSED` fiscal period fails with `FISCAL_PERIOD_CLOSED` and rolls back.

## 4. Acceptance Tests (Implementation PR)
- PO for 100 units receives GRN #1 (60) → `PARTIALLY_RECEIVED`; GRN #2 (40) → `RECEIVED`.
- Receiving 110 against a 100-unit PO → `422 OVER_RECEIVING_NOT_ALLOWED`, no stock movement.
- GRN confirm atomically: increases `stock_balances.on_hand`, recalculates MAC,
  appends one `stock_ledger` IN row per line, and posts DR 1200 / CR 2020.
- Supplier Bill post → DR 2020 (subtotal) + DR 1310 (VAT) / CR 2010 (total) journal entry;
  posted bill becomes immutable.
- RBAC: `sales` gets 403; `warehouse` can confirm GRNs but cannot post bills.
