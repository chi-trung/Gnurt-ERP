# 02 — Business Flows, State Machines & Accounting Rules

This document is the single source of truth for **how modules interact**, **allowed document transitions**, **inventory costing math**, and **automated double-entry journal postings**.

---

## 1. End-to-End Business Cycles

### 1.1 Procure-to-Pay (P2P)
```text
Purchase Requisition (PR)
   └─► Purchase Order (PO)  [Approved]
          ├─► Goods Receipt Note (GRN)  [Confirmed]
          │      ├─► StockBalance: on_hand += qty, avg_cost recalculated
          │      ├─► StockLedger:  append IN movement
          │      └─► JournalEntry: DR 1200 Inventory / CR 2020 GRNI Clearing
          │
          └─► Supplier Bill  [Posted]
                 ├─► JournalEntry: DR 2020 GRNI + DR 1310 Input VAT / CR 2010 AP
                 └─► Supplier Payment  [Posted]
                        └─► JournalEntry: DR 2010 AP / CR 1010 Cash or 1020 Bank
```

*Partial Receipts Supported:* A single `PO` for `100` units may have GRN #1 (`60` units → `PO` status becomes `PARTIALLY_RECEIVED`) and GRN #2 (`40` units → `PO` status becomes `RECEIVED`). Over-receiving beyond `ordered_qty` is rejected by default.

---

### 1.2 Order-to-Cash (O2C)
```text
Quotation (QT)  [Accepted]
   └─► Sales Order (SO)  [Approved]
          ├─► Credit Limit Check: (current_ar_balance + so_total) <= customer.credit_limit
          ├─► Stock Reservation:  stock_balances.reserved += qty  (must keep available >= 0)
          │
          ├─► Delivery Order (DO)  [Confirmed]
          │      ├─► StockBalance: on_hand -= qty, reserved -= qty
          │      ├─► StockLedger:  append OUT movement (at current MAC!)
          │      └─► JournalEntry: DR 5010 COGS / CR 1200 Inventory
          │
          └─► Sales Invoice  [Posted]
                 ├─► JournalEntry: DR 1100 AR / CR 4010 Sales Revenue + CR 2110 Output VAT
                 └─► Customer Receipt  [Posted]
                        └─► JournalEntry: DR 1010 Cash or 1020 Bank / CR 1100 AR
```

*Partial Deliveries Supported:* A single `SO` for `50` units may ship via DO #1 (`30` units → `SO` status becomes `PARTIALLY_DELIVERED`) and DO #2 (`20` units → `SO` status becomes `DELIVERED`).

*Sales Return Flow:*
When a customer returns goods from a confirmed `DO`:
1. Create `Sales Return` (`DRAFT` → `APPROVED` → `RECEIVED`).
2. On `RECEIVED`:
   - `StockBalance`: `on_hand += returned_qty` (at the original DO's unit cost so COGS reverses cleanly).
   - `StockLedger`: append `RETURN_IN`.
   - `JournalEntry (COGS Reversal)`: `DR 1200 Inventory / CR 5010 COGS`.
   - Optional linked `Credit Note` reverses revenue & AR: `DR 4020 Sales Returns + DR 2110 Output VAT / CR 1100 AR`.

---

### 1.3 Inventory Costing: Moving Average Cost (MAC)

Tracked per **`(warehouse_id, product_id)`** in `stock_balances.moving_avg_cost`.

**On Goods Receipt (`IN`):**
```text
new_qty      = old_on_hand + received_qty
new_value    = (old_on_hand * old_avg_cost) + (received_qty * po_unit_cost)
new_avg_cost = new_value / new_qty          (scale 4, RoundingMode.HALF_UP)
```

**Worked Example:**
1. Opening stock: `0` units @ `0`
2. GRN #1: Receive `10` units @ `100.0000`
   - `on_hand = 10`, `moving_avg_cost = (0 + 1000) / 10 = 100.0000`
3. GRN #2: Receive `10` units @ `140.0000`
   - `on_hand = 20`, `moving_avg_cost = (1000 + 1400) / 20 = 120.0000`
4. DO #1: Deliver `15` units
   - Unit cost stamped on DO line & StockLedger = **`120.0000`**
   - COGS Journal Entry = `15 * 120 = 1,800.00`
   - Remaining: `on_hand = 5`, `moving_avg_cost = 120.0000` *(OUT movements NEVER change MAC!)*

**On Inter-Warehouse Transfer (`TRANSFER_OUT` / `TRANSFER_IN`):**
- Source warehouse sends out `qty` at source's current `moving_avg_cost` (`on_hand -= qty`).
- Destination warehouse receives `qty` at that same transfer `unit_cost`, recalculating destination's MAC.
- Total company inventory value stays unchanged (no P&L impact).

**On Stock Adjustment (Stock Count):**
- `Surplus` (`counted_qty > system_qty`): `IN` at current MAC (or specified unit cost if `system_qty == 0`).
  - `DR 1200 Inventory / CR 5030 Inventory Adjustment Gain`
- `Shortage` (`counted_qty < system_qty`): `OUT` at current MAC.
  - `DR 5020 Inventory Adjustment Loss / CR 1200 Inventory`

---

### 1.4 HRM & Payroll Cycle (Phase 5)
1. Employees log daily `Attendance` (`PRESENT`, `LATE`, `ABSENT`, `LEAVE`).
2. Employees submit `Leave Request` → Manager/HR approves → blocks conflicting attendance.
3. Monthly `Payroll Run`:
   - Pulls active employees + base salary + unpaid leave deductions + overtime/allowances + simple tax/insurance rules.
   - `DRAFT` → `APPROVED` (locks figures) → `POSTED`:
     - `JournalEntry`: `DR 5110 Salaries & Wages Expense / CR 2210 Salaries Payable`
   - On payout (`PAID`):
     - `JournalEntry`: `DR 2210 Salaries Payable / CR 1020 Bank Account`

---

## 2. Document State Machines

Every transition must be validated inside the domain entity method (never set `status` directly from a controller/service).

### 2.1 Purchase Requisition (`PR`)
`DRAFT` → `PENDING_APPROVAL` → `APPROVED` → `CONVERTED_TO_PO`  
*(Reject from `PENDING_APPROVAL` → `REJECTED`; Cancel from `DRAFT` / `PENDING_APPROVAL` → `CANCELLED`)*

### 2.2 Purchase Order (`PO`)
```text
DRAFT ──submit──► PENDING_APPROVAL ──approve──► APPROVED
  │                     │                          │
  │                     └──reject──► REJECTED      ├──(partial GRN)──► PARTIALLY_RECEIVED
  └──cancel──► CANCELLED                           └──(full GRN)─────► RECEIVED ──► CLOSED
```
- **Cancel Guard:** Cannot cancel a `PO` once any `GRN` is `CONFIRMED`.
- **Edit Guard:** Editable only in `DRAFT` or `REJECTED`.

### 2.3 Goods Receipt Note (`GRN`)
`DRAFT` ──confirm──► `CONFIRMED`  
`DRAFT` ──cancel───► `CANCELLED`  
*(Once `CONFIRMED`, immutable. Mistakes require a Supplier Return or Stock Adjustment.)*

### 2.4 Sales Quotation (`QT`)
`DRAFT` ──send──► `SENT` ──accept──► `ACCEPTED` ──convert──► `CONVERTED_TO_SO`  
*(Also `SENT` → `REJECTED` or `EXPIRED`; `DRAFT`/`SENT` → `CANCELLED`)*

### 2.5 Sales Order (`SO`)
```text
DRAFT ──submit──► PENDING_APPROVAL ──approve──► APPROVED (reserves stock!)
  │                     │                          │
  │                     └──reject──► REJECTED      ├──(partial DO)──► PARTIALLY_DELIVERED
  └──cancel──► CANCELLED                           └──(full DO)─────► DELIVERED ──► CLOSED
```
- **Cancel Guard:** Allowed in `DRAFT`, `PENDING_APPROVAL`, or `APPROVED` **only if zero `DO`s are confirmed**. Cancelling an `APPROVED` SO releases reserved stock (`reserved -= remaining_qty`).

### 2.6 Delivery Order (`DO`)
`DRAFT` ──confirm──► `CONFIRMED` *(deducts `on_hand` & `reserved`, posts COGS)*  
`DRAFT` ──cancel───► `CANCELLED`

### 2.7 Supplier Bill & Sales Invoice
`DRAFT` ──post──► `POSTED` ──(partial payment)──► `PARTIALLY_PAID` ──(full payment)──► `PAID`  
`DRAFT` ──cancel──► `CANCELLED`  
*(Overdue status is computed dynamically: `due_date < today && paid_amount < total_amount`.)*

### 2.8 Journal Entry (`JE`)
`DRAFT` ──post──► `POSTED`  
`POSTED` ──reverse──► creates a new `POSTED` reversal `JE` swapping all Debit/Credit lines (original marked `reversed_by_id`).

**Fiscal Period Guard:** No `JE`, `GRN`, `DO`, `Bill`, `Invoice`, or `Payment` may be posted with a `posting_date` falling inside a **`CLOSED` fiscal period**.

---

## 3. Master Double-Entry Posting Matrix

Every automated posting creates a balanced `journal_entries` record with `source_type` and `source_id`.

| Business Event | Debit Account | Credit Account | Amount Formula |
| --- | --- | --- | --- |
| **GRN Confirmed** | `1200` Inventory | `2020` GRNI Clearing | `SUM(received_qty * po_unit_cost)` |
| **Supplier Bill Posted** | `2020` GRNI Clearing<br>`1310` Input VAT | `2010` Accounts Payable | Net subtotal (GRNI)<br>Tax total (VAT)<br>Gross total (AP) |
| **Supplier Payment Posted** | `2010` Accounts Payable | `1010` Cash / `1020` Bank | Payment amount |
| **DO Confirmed** | `5010` COGS | `1200` Inventory | `SUM(delivered_qty * moving_avg_cost)` |
| **Sales Invoice Posted** | `1100` Accounts Receivable | `4010` Sales Revenue<br>`2110` Output VAT | Gross total (AR)<br>Net subtotal (Revenue)<br>Tax total (VAT) |
| **Customer Receipt Posted** | `1010` Cash / `1020` Bank | `1100` Accounts Receivable | Receipt amount |
| **Sales Return Received** | `1200` Inventory | `5010` COGS | `SUM(return_qty * orig_do_unit_cost)` |
| **Credit Note Posted** | `4020` Sales Returns<br>`2110` Output VAT | `1100` Accounts Receivable | Net / Tax / Gross |
| **Stock Adj. (Surplus)** | `1200` Inventory | `5030` Adj. Gain | `variance_qty * unit_cost` |
| **Stock Adj. (Shortage)** | `5020` Adj. Loss | `1200` Inventory | `abs(variance_qty) * mac` |
| **Payroll Posted** | `5110` Salaries Expense | `2210` Salaries Payable | Total gross/net accrued |
| **Payroll Paid** | `2210` Salaries Payable | `1020` Bank Account | Paid amount |

---

## 4. Document Numbering Standard

Generated atomically from `document_sequences (doc_type, prefix, year, next_value)` using `SELECT ... FOR UPDATE`:

| Document | Format Example |
| --- | --- |
| Purchase Requisition | `PR-2026-00001` |
| Purchase Order | `PO-2026-00001` |
| Goods Receipt Note | `GRN-2026-00001` |
| Supplier Bill | `BILL-2026-00001` |
| Supplier Payment | `PAY-2026-00001` |
| Sales Quotation | `QT-2026-00001` |
| Sales Order | `SO-2026-00001` |
| Delivery Order | `DO-2026-00001` |
| Sales Invoice | `INV-2026-00001` |
| Customer Receipt | `RCP-2026-00001` |
| Sales Return | `SRN-2026-00001` |
| Stock Transfer | `TRF-2026-00001` |
| Stock Adjustment | `ADJ-2026-00001` |
| Journal Entry | `JE-2026-00001` |
| Payroll Run | `PAYR-2026-00001` |
