# Backend Design — Issue #27: Unified AR Receipts & AP Payment Allocation

- **Issue:** #27
- **Implementation PR:** `features/Implementation_PaymentsAllocationApi` (cross-linked in PR body)
- **Spec Reference:** `docs/02-business-flows.md#3` (posting matrix), `docs/03-database-erd.md#v6` (payments, payment_allocations, idempotency_keys), `docs/04-api-conventions.md#2`

## 1. Migration `V12__init_accounting_payments.sql`

> `V11__init_sales_delivery_invoice.sql` owns delivery/invoice/return, so payments continue at **`V12`**.
> `idempotency_keys` already exists from `V2__init_identity.sql`.

| Table | Columns |
| --- | --- |
| `payments` | `id`, `payment_no UNIQUE` (`RCP-…` for receipts, `PAY-…` for payments), `payment_type (RECEIPT\|PAYMENT)`, `partner_type (CUSTOMER\|SUPPLIER)`, `partner_id`, `payment_date DATE`, `payment_method (CASH\|BANK_TRANSFER)`, `amount NUMERIC(19,4) > 0`, `reference_note`, `status (DRAFT\|POSTED\|CANCELLED)`, `journal_entry_id`, `version`, audit cols |
| `payment_allocations` | `id`, `payment_id FK CASCADE`, `target_type (SALES_INVOICE\|SUPPLIER_BILL)`, `target_id`, `allocated_amount NUMERIC(19,4) > 0`, `UNIQUE(payment_id, target_type, target_id)` |

## 2. Payment Model

| Type | Partner | Cash account | Journal entry (posted on `POST /{id}/post`) |
| --- | --- | --- | --- |
| `RECEIPT` (AR) | `CUSTOMER` | `CASH` → `1010`, `BANK_TRANSFER` → `1020` | **DR 1010/1020** `amount` / **CR 1100 Accounts Receivable** `amount` |
| `PAYMENT` (AP) | `SUPPLIER` | `CASH` → `1010`, `BANK_TRANSFER` → `1020` | **DR 2010 Accounts Payable** `amount` / **CR 1010/1020** `amount` |

Rules:
- Allocations must reference documents of the matching partner kind (`RECEIPT` → `SALES_INVOICE`,
  `PAYMENT` → `SUPPLIER_BILL`) and must not exceed the document's outstanding balance
  (validated through the owning module's facade: `SalesFacade` / `PurchasingFacade`).
- The sum of allocations must not exceed the payment `amount`; the unallocated remainder stays
  as an on-account payment.
- Allocation updates `paid_amount` and the target status: `POSTED → PARTIALLY_PAID → PAID`.
- Posting inside a `CLOSED` fiscal period fails with `FISCAL_PERIOD_CLOSED` and rolls back.
- Posted payments are immutable; only `DRAFT` payments can be edited or cancelled.

## 3. Endpoints (`/api/v1/accounting/payments`, `accounting:payment:write`)

| Method | Path | Behaviour |
| --- | --- | --- |
| `GET` | `` | paginated list (`search`, `paymentType`, `status`); response matches `frontend/src/api/accountingApi.ts` `PaymentDto` |
| `GET` | `/{id}` | header + allocations |
| `POST` | `` | create DRAFT (supports optional `Idempotency-Key` header) |
| `PUT` | `/{id}` | update DRAFT (amount, method, date, allocations) |
| `POST` | `/{id}/post` | post the journal entry and apply the allocations |
| `POST` | `/{id}/cancel` | `DRAFT → CANCELLED` |

```json
// POST body
{ "paymentType": "RECEIPT", "partnerType": "CUSTOMER", "partnerId": "…",
  "paymentDate": "2026-12-24", "paymentMethod": "BANK_TRANSFER", "amount": 1000,
  "referenceNote": "Vietcombank transfer 24/12",
  "allocations": [ { "targetType": "SALES_INVOICE", "targetId": "…", "allocatedAmount": 600 } ] }
```
```json
// response
{ "id": "…", "paymentNo": "RCP-2026-00001", "paymentType": "RECEIPT",
  "partnerType": "CUSTOMER", "partnerId": "…", "partnerName": "Saigon Tech Solutions JSC",
  "paymentDate": "2026-12-24", "paymentMethod": "BANK_TRANSFER", "amount": 1000.0000,
  "status": "POSTED", "journalEntryId": "…", "referenceNote": "…",
  "allocations": [ { "id": "…", "targetType": "SALES_INVOICE", "targetId": "…",
                     "allocatedAmount": 600.0000 } ] }
```

## 4. Idempotency
`POST /api/v1/accounting/payments` accepts an optional `Idempotency-Key` header. The key is
stored together with the acting user, endpoint and response body in `idempotency_keys`; a
replayed key returns the stored response without creating a second payment.

## 5. Acceptance Tests (Implementation PR)
- Partial receipt against a posted invoice: invoice becomes `PARTIALLY_PAID` with `paid_amount`
  updated; journal `CUSTOMER_RECEIPT` posts **DR 1020 / CR 1100** for the payment amount.
- Allocating the full remaining balance transitions the invoice to `PAID`; over-allocation is
  rejected (`400`).
- Supplier payment posts **DR 2010 / CR 1010** (cash) and updates the bill to
  `PARTIALLY_PAID` / `PAID`.
- Replaying the same `Idempotency-Key` returns the original payment (no duplicate).
- RBAC: `sales` gets `403`; `accountant` can create and post.
