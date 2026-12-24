# 03 — Database Schema & ERD (`gnurt-erp`)

Database Engine: **PostgreSQL 16**  
Migration Tool: **Flyway** (`backend/src/main/resources/db/migration/`)

---

## 1. Global Schema Conventions
- **Primary Keys:** `UUID` (generated via `gen_random_uuid()` or Java `UUID.randomUUID()`).
- **Money / Prices / Quantities:** `NUMERIC(19, 4)`.
- **Tax / Discount %:** `NUMERIC(7, 4)` (e.g. `10.0000` = 10%).
- **Timestamps:** `TIMESTAMPTZ` (UTC).
- **Audit Columns (on business tables):** `created_at`, `updated_at`, `created_by`, `updated_by`.
- **Optimistic Locking:** `version BIGINT NOT NULL DEFAULT 0` on mutable headers and `stock_balances`.
- **Soft Delete:** Only on Master Data (`is_active BOOLEAN NOT NULL DEFAULT TRUE`). Posted transactional records are NEVER deleted.
- **Unique Constraints:** Always enforce unique document numbers (`po_no`, `so_no`, `grn_no`, etc.).

---

## 2. High-Level Entity Relationship Diagram

```mermaid
erDiagram
    BRANCHES ||--o{ WAREHOUSES : has
    BRANCHES ||--o{ USERS : assigns
    USERS }o--o{ ROLES : has
    ROLES }o--o{ PERMISSIONS : grants

    CATEGORIES ||--o{ PRODUCTS : groups
    UOMS ||--o{ PRODUCTS : measures
    TAXES ||--o{ PRODUCTS : taxes

    SUPPLIERS ||--o{ PURCHASE_ORDERS : receives
    PURCHASE_ORDERS ||--|{ PURCHASE_ORDER_LINES : contains
    PURCHASE_ORDERS ||--o{ GOODS_RECEIPT_NOTES : fulfilled_by
    GOODS_RECEIPT_NOTES ||--|{ GOODS_RECEIPT_NOTE_LINES : contains
    SUPPLIERS ||--o{ SUPPLIER_BILLS : bills
    SUPPLIER_BILLS ||--|{ SUPPLIER_BILL_LINES : contains
    SUPPLIER_BILLS ||--o{ PAYMENTS : settled_by

    CUSTOMERS ||--o{ SALES_ORDERS : places
    SALES_ORDERS ||--|{ SALES_ORDER_LINES : contains
    SALES_ORDERS ||--o{ DELIVERY_ORDERS : fulfilled_by
    DELIVERY_ORDERS ||--|{ DELIVERY_ORDER_LINES : contains
    CUSTOMERS ||--o{ SALES_INVOICES : billed
    SALES_INVOICES ||--|{ SALES_INVOICE_LINES : contains
    SALES_INVOICES ||--o{ PAYMENTS : settled_by

    WAREHOUSES ||--o{ STOCK_BALANCES : holds
    PRODUCTS ||--o{ STOCK_BALANCES : tracked_in
    WAREHOUSES ||--o{ STOCK_LEDGER : records
    PRODUCTS ||--o{ STOCK_LEDGER : moves

    FISCAL_PERIODS ||--o{ JOURNAL_ENTRIES : groups
    JOURNAL_ENTRIES ||--|{ JOURNAL_LINES : balances
    ACCOUNTS ||--o{ JOURNAL_LINES : posts_to
```

---

## 3. Table Specification by Flyway Migration

### V1 — `identity` & System Core
- **`branches`**: `id`, `code UNIQUE`, `name`, `address`, `phone`, `is_active`, audit cols.
- **`departments`**: `id`, `branch_id FK`, `code UNIQUE`, `name`, `manager_id`, `is_active`, audit cols.
- **`users`**: `id`, `email UNIQUE`, `password_hash`, `full_name`, `phone`, `branch_id FK`, `department_id FK`, `status (ACTIVE|LOCKED)`, `last_login_at`, audit cols.
- **`roles`**: `id`, `code UNIQUE`, `name`, `description`, `is_system`.
- **`permissions`**: `id`, `code UNIQUE` (e.g. `sales:order:approve`), `module`, `description`.
- **`user_roles`**: `(user_id, role_id)` PK.
- **`role_permissions`**: `(role_id, permission_id)` PK.
- **`refresh_tokens`**: `id`, `user_id FK`, `token_hash UNIQUE`, `expires_at`, `revoked_at`, `created_at`.
- **`document_sequences`**: `id`, `doc_type`, `prefix`, `fiscal_year`, `next_value BIGINT`, `UNIQUE(doc_type, fiscal_year)`.
- **`audit_logs`**: `id`, `actor_id`, `actor_email`, `action`, `entity_type`, `entity_id`, `entity_no`, `before_json JSONB`, `after_json JSONB`, `ip_address`, `created_at`.
  - Index: `(entity_type, entity_id)`, `(created_at DESC)`.
- **`idempotency_keys`**: `key PK`, `user_id`, `endpoint`, `response_code`, `response_body JSONB`, `created_at`.

### V2 — `masterdata`
- **`company_settings`**: `id`, `company_name`, `tax_code`, `base_currency` (default `'VND'`), `address`, `email`, `phone`, `logo_url`, `updated_at`.
- **`warehouses`**: `id`, `branch_id FK`, `code UNIQUE`, `name`, `address`, `is_active`, audit cols.
- **`categories`**: `id`, `parent_id FK NULL`, `code UNIQUE`, `name`, `is_active`, audit cols.
- **`uoms`**: `id`, `code UNIQUE`, `name`, `is_active`.
- **`taxes`**: `id`, `code UNIQUE`, `name`, `rate NUMERIC(7,4)`, `is_default`, `is_active`.
- **`products`**: `id`, `sku UNIQUE`, `barcode NULL`, `name`, `category_id FK`, `uom_id FK`, `default_tax_id FK NULL`, `standard_cost NUMERIC(19,4)`, `sale_price NUMERIC(19,4)`, `min_stock_level NUMERIC(19,4)`, `image_url NULL`, `is_active`, `version`, audit cols.
- **`customers`**: `id`, `code UNIQUE`, `name`, `tax_code NULL`, `email`, `phone`, `address`, `payment_terms_days INT DEFAULT 30`, `credit_limit NUMERIC(19,4) DEFAULT 0`, `is_active`, `version`, audit cols.
- **`suppliers`**: `id`, `code UNIQUE`, `name`, `tax_code NULL`, `email`, `phone`, `address`, `payment_terms_days INT DEFAULT 30`, `is_active`, `version`, audit cols.
- **`accounts`** (Chart of Accounts): `id`, `code UNIQUE`, `name`, `account_type (ASSET|LIABILITY|EQUITY|REVENUE|EXPENSE)`, `normal_balance (DEBIT|CREDIT)`, `parent_id FK NULL`, `is_postable BOOLEAN`, `is_active`.

### V3 — `inventory`
- **`stock_balances`**: `id`, `warehouse_id FK`, `product_id FK`, `on_hand_qty NUMERIC(19,4) NOT NULL DEFAULT 0`, `reserved_qty NUMERIC(19,4) NOT NULL DEFAULT 0`, `moving_avg_cost NUMERIC(19,4) NOT NULL DEFAULT 0`, `version BIGINT NOT NULL DEFAULT 0`, `updated_at`,
  - `UNIQUE(warehouse_id, product_id)`
  - `CHECK (on_hand_qty >= 0)`
  - `CHECK (reserved_qty >= 0)`
  - `CHECK (on_hand_qty >= reserved_qty)`
- **`stock_ledger`** (append-only): `id`, `warehouse_id FK`, `product_id FK`, `movement_type (IN|OUT|TRANSFER_IN|TRANSFER_OUT|ADJ_IN|ADJ_OUT|RETURN_IN|OPENING)`, `qty_delta NUMERIC(19,4)`, `unit_cost NUMERIC(19,4)`, `total_cost NUMERIC(19,4)`, `balance_after NUMERIC(19,4)`, `avg_cost_after NUMERIC(19,4)`, `reference_type`, `reference_id`, `reference_no`, `movement_date TIMESTAMPTZ`, `notes`, `created_by`, `created_at`.
  - Index: `(warehouse_id, product_id, movement_date DESC)`, `(reference_type, reference_id)`.
- **`stock_transfers`**: `id`, `transfer_no UNIQUE`, `from_warehouse_id FK`, `to_warehouse_id FK`, `transfer_date DATE`, `status (DRAFT|COMPLETED|CANCELLED)`, `notes`, `version`, audit cols.
- **`stock_transfer_lines`**: `id`, `transfer_id FK`, `product_id FK`, `qty NUMERIC(19,4)`, `unit_cost NUMERIC(19,4)`.
- **`stock_adjustments`**: `id`, `adjustment_no UNIQUE`, `warehouse_id FK`, `adjustment_date DATE`, `reason`, `status (DRAFT|PENDING_APPROVAL|APPROVED|REJECTED|CANCELLED)`, `approved_by`, `approved_at`, `version`, audit cols.
- **`stock_adjustment_lines`**: `id`, `adjustment_id FK`, `product_id FK`, `system_qty NUMERIC(19,4)`, `counted_qty NUMERIC(19,4)`, `variance_qty NUMERIC(19,4)`, `unit_cost NUMERIC(19,4)`.

### V4 — `purchasing`
- **`purchase_requisitions`**: `id`, `pr_no UNIQUE`, `branch_id FK`, `requester_id FK`, `request_date DATE`, `needed_date DATE`, `status`, `notes`, `approved_by`, `approved_at`, `version`, audit cols.
- **`purchase_requisition_lines`**: `id`, `pr_id FK`, `product_id FK`, `qty NUMERIC(19,4)`, `estimated_price NUMERIC(19,4)`, `notes`.
- **`purchase_orders`**: `id`, `po_no UNIQUE`, `pr_id FK NULL`, `supplier_id FK`, `warehouse_id FK`, `order_date DATE`, `expected_date DATE`, `status`, `subtotal NUMERIC(19,4)`, `discount_amount NUMERIC(19,4)`, `tax_amount NUMERIC(19,4)`, `total_amount NUMERIC(19,4)`, `notes`, `approved_by`, `approved_at`, `version`, audit cols.
- **`purchase_order_lines`**: `id`, `po_id FK`, `product_id FK`, `ordered_qty NUMERIC(19,4)`, `received_qty NUMERIC(19,4) DEFAULT 0`, `unit_price NUMERIC(19,4)`, `discount_rate NUMERIC(7,4) DEFAULT 0`, `tax_rate NUMERIC(7,4) DEFAULT 0`, `line_total NUMERIC(19,4)`.
- **`goods_receipt_notes`**: `id`, `grn_no UNIQUE`, `po_id FK`, `supplier_id FK`, `warehouse_id FK`, `receipt_date DATE`, `status (DRAFT|CONFIRMED|CANCELLED)`, `notes`, `confirmed_by`, `confirmed_at`, `version`, audit cols.
- **`goods_receipt_note_lines`**: `id`, `grn_id FK`, `po_line_id FK`, `product_id FK`, `received_qty NUMERIC(19,4)`, `unit_cost NUMERIC(19,4)`.
- **`supplier_bills`**: `id`, `bill_no UNIQUE`, `supplier_invoice_ref NULL`, `supplier_id FK`, `po_id FK NULL`, `grn_id FK NULL`, `bill_date DATE`, `due_date DATE`, `status (DRAFT|POSTED|PARTIALLY_PAID|PAID|CANCELLED)`, `subtotal`, `tax_amount`, `total_amount`, `paid_amount DEFAULT 0`, `journal_entry_id FK NULL`, `version`, audit cols.
- **`supplier_bill_lines`**: `id`, `bill_id FK`, `product_id FK NULL`, `description`, `qty`, `unit_price`, `tax_rate`, `line_total`.

### V5 — `sales`
- **`quotations`**: `id`, `qt_no UNIQUE`, `customer_id FK`, `salesperson_id FK`, `quote_date DATE`, `valid_until DATE`, `status`, `subtotal`, `discount_amount`, `tax_amount`, `total_amount`, `notes`, `version`, audit cols.
- **`quotation_lines`**: `id`, `qt_id FK`, `product_id FK`, `qty`, `unit_price`, `discount_rate`, `tax_rate`, `line_total`.
- **`sales_orders`**: `id`, `so_no UNIQUE`, `qt_id FK NULL`, `customer_id FK`, `warehouse_id FK`, `salesperson_id FK`, `order_date DATE`, `expected_delivery_date DATE`, `status`, `subtotal`, `discount_amount`, `tax_amount`, `total_amount`, `notes`, `approved_by`, `approved_at`, `version`, audit cols.
- **`sales_order_lines`**: `id`, `so_id FK`, `product_id FK`, `ordered_qty`, `reserved_qty DEFAULT 0`, `delivered_qty DEFAULT 0`, `unit_price`, `discount_rate`, `tax_rate`, `line_total`.
- **`delivery_orders`**: `id`, `do_no UNIQUE`, `so_id FK`, `customer_id FK`, `warehouse_id FK`, `delivery_date DATE`, `status (DRAFT|CONFIRMED|CANCELLED)`, `shipping_address`, `notes`, `confirmed_by`, `confirmed_at`, `version`, audit cols.
- **`delivery_order_lines`**: `id`, `do_id FK`, `so_line_id FK`, `product_id FK`, `delivered_qty`, `unit_cost` *(stamped with MAC at confirmation!)*.
- **`sales_invoices`**: `id`, `invoice_no UNIQUE`, `customer_id FK`, `so_id FK NULL`, `do_id FK NULL`, `invoice_date DATE`, `due_date DATE`, `status (DRAFT|POSTED|PARTIALLY_PAID|PAID|CANCELLED)`, `subtotal`, `discount_amount`, `tax_amount`, `total_amount`, `paid_amount DEFAULT 0`, `journal_entry_id FK NULL`, `version`, audit cols.
- **`sales_invoice_lines`**: `id`, `invoice_id FK`, `product_id FK NULL`, `description`, `qty`, `unit_price`, `discount_rate`, `tax_rate`, `line_total`.
- **`sales_returns`**: `id`, `return_no UNIQUE`, `do_id FK`, `customer_id FK`, `warehouse_id FK`, `return_date DATE`, `reason`, `status (DRAFT|PENDING_APPROVAL|APPROVED|RECEIVED|CANCELLED)`, `approved_by`, `version`, audit cols.
- **`sales_return_lines`**: `id`, `return_id FK`, `do_line_id FK`, `product_id FK`, `returned_qty`, `unit_cost`.

### V6 — `accounting`
- **`fiscal_periods`**: `id`, `code UNIQUE` (e.g. `2026-12`), `start_date DATE`, `end_date DATE`, `status (OPEN|CLOSED)`, `closed_by`, `closed_at`.
- **`journal_entries`**: `id`, `entry_no UNIQUE`, `fiscal_period_id FK`, `posting_date DATE`, `description`, `source_type (MANUAL|GRN|BILL|SUPPLIER_PAYMENT|DO|INVOICE|CUSTOMER_RECEIPT|SALES_RETURN|STOCK_ADJ|PAYROLL)`, `source_id UUID NULL`, `source_no NULL`, `status (DRAFT|POSTED)`, `reversed_by_id FK NULL`, `posted_by`, `posted_at`, `version`, audit cols.
- **`journal_lines`**: `id`, `entry_id FK`, `account_id FK`, `partner_type NULL (CUSTOMER|SUPPLIER|EMPLOYEE)`, `partner_id NULL`, `debit NUMERIC(19,4) NOT NULL DEFAULT 0`, `credit NUMERIC(19,4) NOT NULL DEFAULT 0`, `line_note`.
  - `CHECK (debit >= 0 AND credit >= 0)`
  - `CHECK ((debit > 0 AND credit = 0) OR (credit > 0 AND debit = 0))`
  - Index: `(account_id, entry_id)`, `(partner_type, partner_id)`.
- **`payments`** (unified AR Receipts & AP Payments): `id`, `payment_no UNIQUE`, `payment_type (RECEIPT|PAYMENT)`, `partner_type (CUSTOMER|SUPPLIER)`, `partner_id UUID`, `payment_date DATE`, `payment_method (CASH|BANK_TRANSFER)`, `cash_account_id FK`, `amount NUMERIC(19,4)`, `reference_note`, `status (DRAFT|POSTED|CANCELLED)`, `journal_entry_id FK NULL`, `version`, audit cols.
- **`payment_allocations`**: `id`, `payment_id FK`, `target_type (SALES_INVOICE|SUPPLIER_BILL)`, `target_id UUID`, `allocated_amount NUMERIC(19,4)`.

### V7 — `hrm` (Phase 5)
- **`employees`**: `id`, `employee_code UNIQUE`, `user_id FK NULL`, `full_name`, `email UNIQUE`, `phone`, `department_id FK`, `branch_id FK`, `position_title`, `hire_date DATE`, `base_salary NUMERIC(19,4)`, `status (ACTIVE|INACTIVE|TERMINATED)`, audit cols.
- **`attendance_records`**: `id`, `employee_id FK`, `work_date DATE`, `check_in TIMESTAMPTZ NULL`, `check_out TIMESTAMPTZ NULL`, `status (PRESENT|LATE|ABSENT|LEAVE)`, `notes`, `UNIQUE(employee_id, work_date)`.
- **`leave_requests`**: `id`, `employee_id FK`, `leave_type (ANNUAL|SICK|UNPAID)`, `start_date DATE`, `end_date DATE`, `total_days NUMERIC(5,2)`, `reason`, `status (PENDING|APPROVED|REJECTED|CANCELLED)`, `approved_by`, `approved_at`, audit cols.
- **`payroll_runs`**: `id`, `payroll_no UNIQUE`, `period_month VARCHAR(7) UNIQUE` (e.g. `2026-12`), `status (DRAFT|APPROVED|POSTED|PAID)`, `total_gross`, `total_deduction`, `total_net`, `journal_entry_id FK NULL`, `approved_by`, `paid_at`, audit cols.
- **`payroll_lines`**: `id`, `payroll_run_id FK`, `employee_id FK`, `base_salary`, `working_days`, `unpaid_leave_days`, `allowance_amount`, `deduction_amount`, `net_salary`.
