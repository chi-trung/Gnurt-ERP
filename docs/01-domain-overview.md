# 01 — Domain Overview & RBAC Matrix (`gnurt-erp`)

## 1. Enterprise Model
`gnurt-erp` models a **Multi-Warehouse Commercial & Distribution Company** (e.g., distributing consumer electronics, office supplies, or industrial goods):
- Buys goods in bulk from **Suppliers** (`Procure-to-Pay`).
- Stores goods across one or more **Branches / Warehouses**.
- Sells goods (both cash and credit terms, e.g. Net 15 / Net 30) to B2B/B2C **Customers** (`Order-to-Cash`).
- Tracks real-time inventory value using **Moving Average Cost (MAC)**.
- Automatically maintains double-entry accounting books (`General Ledger`, `AR/AP`, `P&L`, `Trial Balance`).
- Manages employees, attendance, leave, and monthly payroll (`HRM`).

**Default Currency:** `VND` (or configurable per company; recommended demo default: `USD` or `VND` — pick `USD` for cleaner international readability on GitHub, OR `VND` with 0 decimal display. Let's standardize storage at `NUMERIC(19,4)` with `company_settings.base_currency = 'VND'` and currency formatting helper configurable from settings so switching is effortless).

---

## 2. ERP Glossary (Plain-Language Reference)

| Term | Full Name | Meaning in `gnurt-erp` |
| --- | --- | --- |
| **SKU** | Stock Keeping Unit | Unique product code (e.g. `SKU-LAP-001`). |
| **UoM** | Unit of Measure | Unit sold/stocked (e.g. `PCS`, `BOX`, `KG`). |
| **PR** | Purchase Requisition | Internal request to buy items (before sending to a supplier). |
| **PO** | Purchase Order | Formal binding order sent to a Supplier. |
| **GRN** | Goods Receipt Note | Warehouse document confirming physical items arrived against a PO. |
| **AP** | Accounts Payable | Money the company owes to Suppliers (unpaid bills). |
| **QT** | Quotation | Price offer sent to a Customer before they commit. |
| **SO** | Sales Order | Confirmed customer order; reserves stock. |
| **DO** | Delivery Order | Warehouse document confirming items left the warehouse to a Customer. |
| **AR** | Accounts Receivable | Money Customers owe to the company (unpaid invoices). |
| **MAC** | Moving Average Cost | Inventory valuation method updated on every receipt: `(OldQty*OldCost + NewQty*NewCost) / (OldQty + NewQty)`. |
| **COGS** | Cost of Goods Sold | Purchase cost of the exact goods delivered to a customer. |
| **GRNI** | Goods Received Not Invoiced | Clearing liability account bridged between GRN and Supplier Bill. |
| **CoA** | Chart of Accounts | Numbered list of accounting accounts (Assets, Liabilities, Equity, Revenue, Expense). |
| **GL** | General Ledger | Complete history of posted double-entry Journal Lines. |
| **P&L** | Profit & Loss | Income statement: `Revenue - COGS - Operating Expenses = Net Profit`. |
| **Credit Limit** | Customer Credit Limit | Maximum unpaid AR balance a customer is allowed before SO approval is blocked. |
| **On-Hand / Reserved / Available** | Stock Quantities | `available = on_hand - reserved`. Reserved belongs to approved but undelivered SOs. |

---

## 3. Standard Chart of Accounts (CoA) Seed
Minimal, clean accounting structure (inspired by international & Vietnamese TT200 mapping):

| Code | Name | Type | Normal Balance | Usage |
| --- | --- | --- | --- | --- |
| `1010` | Cash on Hand | ASSET | DEBIT | Cash receipts/payments |
| `1020` | Bank Account | ASSET | DEBIT | Bank transfers |
| `1100` | Accounts Receivable (AR) | ASSET | DEBIT | Customer unpaid invoices |
| `1200` | Inventory | ASSET | DEBIT | Value of goods in warehouse |
| `1310` | Input VAT Receivable | ASSET | DEBIT | Deductible tax on purchases |
| `2010` | Accounts Payable (AP) | LIABILITY | CREDIT | Supplier unpaid bills |
| `2020` | GRNI Clearing | LIABILITY | CREDIT | Goods received awaiting bill |
| `2110` | Output VAT Payable | LIABILITY | CREDIT | Tax collected on sales |
| `2210` | Salaries Payable | LIABILITY | CREDIT | Accrued payroll before payout |
| `3010` | Owner's Equity | EQUITY | CREDIT | Opening capital |
| `3020` | Retained Earnings | EQUITY | CREDIT | Accumulated profit/loss |
| `4010` | Sales Revenue | REVENUE | CREDIT | Gross product sales |
| `4020` | Sales Returns & Allowances | REVENUE | DEBIT | Contra-revenue for returns |
| `5010` | Cost of Goods Sold (COGS) | EXPENSE | DEBIT | Cost of delivered inventory |
| `5020` | Inventory Adjustment Loss | EXPENSE | DEBIT | Shrinkage / damaged stock |
| `5030` | Inventory Adjustment Gain | REVENUE | CREDIT | Surplus stock found |
| `5110` | Salaries & Wages Expense | EXPENSE | DEBIT | Monthly payroll expense |
| `5190` | General Operating Expense | EXPENSE | DEBIT | Misc expenses |

---

## 4. Roles Overview

| Role Code | Role Name | Primary Responsibilities |
| --- | --- | --- |
| `ADMIN` | System Administrator | Full access, user/role management, branch/system settings, audit logs |
| `DIRECTOR` | Director / Approver | View all reports/dashboards, approve PR/PO/SO/Adjustments/Leave/Payroll |
| `PURCHASING` | Purchasing Officer | Manage suppliers, create PR/PO, submit for approval, enter Supplier Bills |
| `WAREHOUSE` | Warehouse Keeper | Receive GRN, confirm DO, execute Stock Transfers & Stock Counts |
| `SALES` | Sales Executive | Manage customers, create Quotations & SOs, view available stock (no cost!) |
| `ACCOUNTANT` | Accountant | Post Bills/Invoices, record AR/AP Payments, manage Journal Entries & Reports |
| `HR` | HR Manager | Manage employees, attendance, leave approval, draft Payroll Runs |

> **Field-Level Visibility Rule:** `SALES` users MUST NOT see `cost_price`, `moving_avg_cost`, or `gross_margin` in API responses or UI screens. Only `ADMIN`, `DIRECTOR`, `PURCHASING`, `WAREHOUSE` (optional cost hidden or shown depending on setting), and `ACCOUNTANT` can see cost prices (`inventory:cost:read`).

---

## 5. RBAC Permission Matrix

Permission naming format: **`{module}:{resource}:{action}`**.
Actions: `read`, `create`, `update`, `delete`, `submit`, `approve`, `post`, `cancel`, `export`.

| Permission | ADMIN | DIRECTOR | PURCHASING | WAREHOUSE | SALES | ACCOUNTANT | HR |
| --- | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| `identity:user:manage` | ✓ | | | | | | |
| `identity:role:manage` | ✓ | | | | | | |
| `identity:audit:read` | ✓ | ✓ | | | | ✓ | |
| `masterdata:product:read` | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | |
| `masterdata:product:write` | ✓ | | ✓ | | | | |
| `masterdata:partner:read` | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | |
| `masterdata:partner:write` | ✓ | | ✓ (sup) | | ✓ (cus) | | |
| `masterdata:warehouse:manage` | ✓ | ✓ | | ✓ | | | |
| `masterdata:coa:manage` | ✓ | | | | | ✓ | |
| `purchasing:pr:read` | ✓ | ✓ | ✓ | | | ✓ | |
| `purchasing:pr:write` | ✓ | | ✓ | | | | |
| `purchasing:pr:approve` | ✓ | ✓ | | | | | |
| `purchasing:po:read` | ✓ | ✓ | ✓ | ✓ | | ✓ | |
| `purchasing:po:write` | ✓ | | ✓ | | | | |
| `purchasing:po:approve` | ✓ | ✓ | | | | | |
| `purchasing:bill:write` | ✓ | | ✓ | | | ✓ | |
| `purchasing:bill:post` | ✓ | | | | | ✓ | |
| `inventory:stock:read` | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | |
| `inventory:cost:read` | ✓ | ✓ | ✓ | | | ✓ | |
| `inventory:grn:write` | ✓ | | | ✓ | | | |
| `inventory:grn:confirm` | ✓ | | | ✓ | | | |
| `inventory:do:write` | ✓ | | | ✓ | | | |
| `inventory:do:confirm` | ✓ | | | ✓ | | | |
| `inventory:transfer:write` | ✓ | | | ✓ | | | |
| `inventory:adjustment:write` | ✓ | | | ✓ | | | |
| `inventory:adjustment:approve` | ✓ | ✓ | | | | ✓ | |
| `sales:quotation:write` | ✓ | | | | ✓ | | |
| `sales:order:read` | ✓ | ✓ | | ✓ | ✓ | ✓ | |
| `sales:order:write` | ✓ | | | | ✓ | | |
| `sales:order:approve` | ✓ | ✓ | | | | | |
| `sales:invoice:write` | ✓ | | | | | ✓ | |
| `sales:invoice:post` | ✓ | | | | | ✓ | |
| `sales:return:write` | ✓ | | | ✓ | ✓ | | |
| `sales:return:approve` | ✓ | ✓ | | | | ✓ | |
| `accounting:journal:read` | ✓ | ✓ | | | | ✓ | |
| `accounting:journal:write` | ✓ | | | | | ✓ | |
| `accounting:journal:post` | ✓ | | | | | ✓ | |
| `accounting:payment:write` | ✓ | | | | | ✓ | |
| `accounting:period:manage` | ✓ | | | | | ✓ | |
| `accounting:report:read` | ✓ | ✓ | | | | ✓ | |
| `hrm:employee:read` | ✓ | ✓ | | | | ✓ | ✓ |
| `hrm:employee:write` | ✓ | | | | | | ✓ |
| `hrm:leave:approve` | ✓ | ✓ | | | | | ✓ |
| `hrm:payroll:write` | ✓ | | | | | | ✓ |
| `hrm:payroll:approve` | ✓ | ✓ | | | | ✓ | |
| `reporting:dashboard:read` | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ |
| `reporting:export:execute` | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ |

> **Ownership Scoping (Optional Enhancement):** `SALES` users may optionally be restricted to viewing only Sales Orders where `created_by = currentUser.id` or `salesperson_id = currentUser.id` unless they have `sales:order:read_all`.
