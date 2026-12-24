# 06 — Phased Implementation Roadmap (`gnurt-erp`)

Build **strictly one vertical slice (backend + DB migration + tests + frontend UI) at a time**. Do not start a new phase until the current phase's Definition of Done passes.

---

## Phase 0 — Repository Bootstrap & Infrastructure
**Scope:**
- `infra/docker-compose.yml` (`postgres:16`, `redis:7`, `minio/minio`).
- `backend/`: Spring Boot 3.x (Java 21, Maven Wrapper) with Flyway, Security, JPA, MapStruct, SpringDoc OpenAPI, Testcontainers dependencies configured.
- `frontend/`: React + Vite + TypeScript (`strict: true`) + `shadcn/ui` + Tailwind CSS + TanStack Table v8 + TanStack Query + React Hook Form + Zod + Axios + Zustand + `lucide-react` + Day.js + Recharts.
- Shared backend utilities: `ApiResponse`, `PageResponse`, `GlobalExceptionHandler`, `AppException`, `ErrorCode`, `DocumentSequenceService`.
- Shared frontend shell: `MainErpLayout`, `StatusTag`, `PermissionGate`, `CurrencyText`, `http.ts` interceptor.

**Definition of Done:**
- `docker compose up -d` starts Postgres, Redis, MinIO healthy.
- `GET /actuator/health` returns `UP` and `/swagger-ui.html` opens.
- Frontend builds and renders login/shell cleanly.

---

## Phase 1 — Identity, RBAC & Master Data (`V1`, `V2`)
**Scope:**
- JWT login, refresh rotation, logout, `/auth/me`.
- Users, Branches, Departments, Roles, Permissions (seeded with all matrix entries from `01-domain-overview.md`).
- Audit log listener (`audit_logs`).
- Master Data CRUD: Company Settings, Warehouses, Categories, UoMs, Taxes, Products (with Excel import/export), Customers, Suppliers, Chart of Accounts (seeded from `01-domain-overview.md`).
- Seed demo accounts listed in `README.md`.

**Definition of Done:**
- Unauthorized/forbidden tests pass (`401` and `403` enforced).
- `SALES` role cannot see product `standard_cost` or inventory cost fields.
- Master data UI tables & modals work with server pagination and filtering.

---

## Phase 2 — Inventory Engine & Procure-to-Pay (`V3`, `V4`)
**Scope:**
- `inventory`: `StockBalance`, `StockLedger`, Moving Average Cost calculation, `GRN`, `StockTransfer`, `StockAdjustment` (with approval workflow).
- `purchasing`: `PR` → `PO` (approval workflow) → `GRN` (confirm updates stock + MAC) → `SupplierBill` (posting updates AP).
- Basic `accounting` facade stub or early `JournalEntry` engine (recommended: build minimal `FiscalPeriod` + `JournalEntry` posting engine right here so GRN & Bill immediately generate real balanced entries!).

**Critical Tests:**
- Moving Average Cost worked example from `02-business-flows.md` (10 @ 100 + 10 @ 140 → 120; issuing 15 keeps MAC at 120).
- Partial PO receipt updates PO status (`PARTIALLY_RECEIVED` → `RECEIVED`).
- Over-receiving beyond ordered quantity throws `OVER_RECEIVING_NOT_ALLOWED`.
- Cancelling PO with a confirmed GRN is rejected.

---

## Phase 3 — Order-to-Cash & Full Double-Entry Accounting (`V5`, `V6`)
**Scope:**
- `sales`: `Quotation` → `SalesOrder` (credit limit check + **stock reservation**) → `DeliveryOrder` (deducts on-hand & reserved, stamps MAC, posts COGS) → `SalesInvoice` (posts Revenue/VAT/AR) → `SalesReturn`.
- `accounting`: Complete `FiscalPeriod` close/reopen, manual `JournalEntry` + reversal, unified `Payment` & `PaymentAllocation` (AR Receipts & AP Payments), Financial Reports (`General Ledger`, `Trial Balance`, `P&L`, `AR Aging`, `AP Aging`).
- PDF generation for `PO`, `GRN`, `SO`, `DO`, `Sales Invoice`.

**Critical Tests:**
- **Concurrency test (Testcontainers + ExecutorService):** Two threads simultaneously confirming Delivery Orders for `4` units each when only `5` exist → exactly ONE succeeds, ONE fails with `INSUFFICIENT_STOCK`, final stock is `1`, never negative!
- Cancelling an `APPROVED` SO releases reserved stock cleanly.
- Every automated Journal Entry satisfies `SUM(debit) == SUM(credit)`.
- Posting into a `CLOSED` fiscal period throws `FISCAL_PERIOD_CLOSED`.
- Trial Balance total debits equal total credits across all posted entries.

---

## Phase 4 — Executive Dashboard, Reporting & Approval Inbox
**Scope:**
- Real SQL/CTE-powered Dashboard: Revenue vs COGS vs Gross Profit (monthly trend), AR/AP totals & overdue alerts, Low-stock alerts, Top selling products/customers, Pending Approvals queue.
- Unified **Approvals Inbox** page pulling pending `PR`, `PO`, `SO`, `StockAdjustment`, `SalesReturn`, and `LeaveRequest`.
- Excel exports for Sales Summary, Inventory Valuation, and Trial Balance.
- MinIO attachment upload/download on PO, SO, Bill, Invoice.

**Definition of Done:**
- Zero hardcoded mock numbers anywhere in the dashboard.
- Dashboard numbers match Accounting `P&L` and `StockBalances` valuation.

---

## Phase 5 — HRM & Payroll (`V7`)
**Scope:**
- Employees CRUD (linked optionally to `users`).
- Attendance tracking & Leave Request approval workflow.
- Monthly Payroll Run (`DRAFT` → `APPROVED` → `POSTED` → `PAID`) generating real balanced `JournalEntry` rows.

**Definition of Done:**
- Payroll posting creates `DR 5110 / CR 2210` and payout creates `DR 2210 / CR 1020`.
- Unpaid leave days deduct accurately from `net_salary`.

---

## Phase 6 — Realistic Seed Data & Portfolio Polish
**Scope:**
- Idempotent `DemoDataSeeder` (active under `demo` profile) generating **6 months of realistic history for Gnurt Distribution Co., Ltd.** (IT & Office Equipment B2B — no `"Product A"` / `"Customer 1"` placeholders!):
  - 2 branches (`BR-HCM`, `BR-HN`), 3 warehouses (`WH-HCM-01`, `WH-HCM-02`, `WH-HN-01`).
  - 25–30 realistic SKUs across 4 categories (`CAT-LAP`, `CAT-MON`, `CAT-ACC`, `CAT-OFF`), 12 B2B customers (SMEs/schools/resellers with varied credit limits), 6 Tier-1 suppliers.
  - 40+ POs/GRNs/Bills, 60+ SOs/DOs/Invoices (mix of Paid, Partially Paid, Overdue, Draft, Pending Approval), inter-warehouse transfers, adjustments, 2 sales returns, and 15 employees with payroll runs.
- Root `README.md` polish: architecture diagram, screenshots/GIFs, live demo accounts, key engineering highlights.
- GitHub Actions CI workflow (`.github/workflows/ci.yml`): backend `./mvnw test` + frontend `pnpm typecheck && pnpm build`.
- Production-ready multi-stage `Dockerfile` for backend and frontend + root `docker-compose.prod.yml`.
