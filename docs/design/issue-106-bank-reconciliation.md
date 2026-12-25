# Design — Bank Statement CSV Import & Auto-Reconciliation (`#106`)

- **Issue:** `#106`
- **Module:** `accounting`
- **Migration:** `V22__init_bank_reconciliation.sql`

## 1. Purpose & Matching Logic
Import CSV bank statements and auto-match transactions against open AR `SalesInvoice`s and AP `SupplierBill`s:
- Parse columns: `transaction_date`, `reference`, `description`, `amount` (positive = inflow/AR, negative = outflow/AP).
- Matching score:
  - Exact invoice/bill number inside `reference` or `description` + exact amount → `SUGGESTED` (high confidence `1.00`).
  - Exact amount match on single open document → `SUGGESTED` (`0.75`).
  - Otherwise `UNMATCHED`.
- Confirming a match creates a real `POSTED` payment via `PaymentService` with deterministic `Idempotency-Key: bank-recon-{lineId}`.

## 2. Schema (`V22__init_bank_reconciliation.sql`)
- `bank_statements` (`id`, `statement_no` unique, `account_code`, `file_name`, `imported_at`, `total_lines INT`, `matched_lines INT`, audit cols)
- `bank_statement_lines` (`id`, `statement_id`, `tx_date`, `reference`, `description`, `amount NUMERIC(19,4)`, `match_status` [`UNMATCHED`, `SUGGESTED`, `RECONCILED`, `IGNORED`], `suggested_doc_type`, `suggested_doc_id`, `suggested_doc_no`, `confidence NUMERIC(5,2)`, `payment_id`, audit cols)

## 3. API Endpoints
- `GET /api/v1/accounting/bank-reconciliation/statements` (`accounting:payment:write` or `accounting:report:read`)
- `GET /api/v1/accounting/bank-reconciliation/statements/{id}/lines`
- `POST /api/v1/accounting/bank-reconciliation/import-csv` (multipart `file`, `accountCode` default `1020`)
- `POST /api/v1/accounting/bank-reconciliation/reconcile` (`{ lineIds: [...] }` or line-to-doc overrides) → posts payments atomically and marks lines `RECONCILED`.
