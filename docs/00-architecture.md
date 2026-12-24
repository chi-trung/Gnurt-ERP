# 00 — Architecture Design (`gnurt-erp`)

## 1. Key Architectural Decisions

### 1.1 Monorepo vs Two Separate Repositories
**Decision: Monorepo (`gnurt-erp/`)** containing `docs/`, `infra/`, `backend/`, and `frontend/`.
- Single GitHub link to showcase on CV and README.
- One-command local startup (`docker compose up -d`).
- Docs, API contracts, Flyway migrations, and UI types stay synchronized in one commit history.
- AI coding agents can inspect backend DTOs, docs, and frontend calls in a single workspace.

*(Enterprise teams only split into polyrepo when FE and BE have separate release cycles, independent permissions, and large dedicated squads.)*

### 1.2 Modular Monolith vs Microservices
**Decision: Modular Monolith** (single Spring Boot 3 application with strict internal module boundaries).

Why ERPs almost always start as Modular Monoliths (like Odoo, ERPNext, and core ERP modules):
- **Strong ACID transactions across modules:** Confirming a Delivery Order must atomically decrement stock, append the Stock Ledger, calculate COGS, update Sales Order delivered quantities, and post the double-entry Journal Entry. A single PostgreSQL transaction makes this 100% consistent without Sagas or 2PC complexity.
- **Zero network overhead & simple operations:** One container, one database, one CI pipeline.
- **Future-proof extraction:** Because modules talk only via `api/` facades and events, a heavy module (e.g., `reporting`, PDF/Excel export worker, or `hrm`) can later be extracted into a separate service if scale ever demands it.

### 1.3 Clean Architecture inside a Modular Monolith
These concepts are **orthogonal** and combine cleanly:
- **Modular Monolith** = how you slice the system *vertically* into business modules (`purchasing`, `sales`, `inventory`, `accounting`, ...).
- **Clean Architecture (pragmatic)** = how you organize layers *inside* each module so business rules don't leak into controllers or raw SQL.

---

## 2. Backend Package Structure (`backend/`)

Root package: `com.gnurt.erp`

```text
backend/src/main/java/com/gnurt/erp/
├── GnurtErpApplication.java
├── shared/                              # Cross-cutting infrastructure (no business rules)
│   ├── config/                          # SecurityConfig, OpenApiConfig, JpaAuditingConfig, CorsConfig, RedisConfig
│   ├── web/                             # ApiResponse, PageResponse, GlobalExceptionHandler, TraceIdFilter
│   ├── exception/                       # AppException, ErrorCode
│   ├── domain/                          # BaseEntity, AuditableEntity, Money/Quantity helpers
│   ├── sequence/                        # DocumentSequenceService (PO-2026-00001 generator)
│   ├── storage/                         # FileStorageService (MinIO implementation)
│   └── security/                        # JwtService, SecurityContextHelper, CustomUserDetails
│
└── modules/
    ├── identity/                        # Auth, Users, Roles, Permissions, Departments, Audit Logs
    ├── masterdata/                      # Branches, Warehouses, Products, Categories, UoM, Partners, Taxes, CoA
    ├── inventory/                       # StockBalance, StockLedger, Transfers, Adjustments, Costing
    ├── purchasing/                      # PR, PO, GRN, SupplierBill, SupplierPayment
    ├── sales/                           # Quotation, SO, DO, SalesInvoice, CustomerReceipt, SalesReturn
    ├── accounting/                      # FiscalPeriod, JournalEntry, JournalLine, GL, TrialBalance, P&L
    ├── hrm/                             # Employees, Attendance, LeaveRequests, PayrollRuns
    └── reporting/                       # Read-only KPI dashboards, AR/AP aging, Excel/PDF export
```

### Internal Layering of Each Business Module
Example: `modules/sales/`

```text
sales/
├── api/                                 # Public boundary visible to OTHER modules & HTTP layer
│   ├── SalesFacade.java                 # Interface for cross-module synchronous calls
│   ├── dto/                             # Request / Response DTOs (Java records)
│   └── SalesController.java             # REST endpoints (/api/v1/sales/...)
├── application/                         # Use cases & orchestration (@Transactional)
│   ├── SalesOrderService.java
│   ├── DeliveryOrderService.java
│   ├── SalesInvoiceService.java
│   └── mapper/                          # MapStruct mappers
├── domain/                              # Core business rules, enums, state machines, entities
│   ├── SalesOrder.java
│   ├── SalesOrderLine.java
│   ├── SalesOrderStatus.java            # Enum + allowedTransitions() state machine
│   └── policy/                          # Discount/credit-limit/pricing domain rules
└── infrastructure/                      # Spring Data JPA repositories, custom SQL specs
    ├── SalesOrderRepository.java
    └── SalesOrderSpecifications.java
```

> **Pragmatism Note:** Using JPA entities directly inside `domain/` (instead of duplicating pure POJO + JPA Entity classes) keeps the codebase concise and idiomatic for Spring Boot while preserving real architectural boundaries (no Entity exposed in API, no cross-module Repository imports, state transitions encapsulated on the domain entity itself).

---

## 3. Cross-Module Communication Matrix

| Caller Module | Target Module | Mechanism | Purpose |
| --- | --- | --- | --- |
| `purchasing` | `masterdata` | `MasterDataFacade` (sync) | Validate supplier, product, tax rate, warehouse |
| `purchasing` | `inventory` | `InventoryFacade` (sync, same TX) | Post Goods Receipt (`IN`) & update Moving Average Cost |
| `purchasing` | `accounting` | `AccountingFacade` (sync, same TX) | Post AP bill, GRNI clearing, supplier payment entries |
| `sales` | `masterdata` | `MasterDataFacade` (sync) | Validate customer, credit limit, product, tax |
| `sales` | `inventory` | `InventoryFacade` (sync, same TX) | Reserve stock on SO approve; issue stock (`OUT`) on DO confirm |
| `sales` | `accounting` | `AccountingFacade` (sync, same TX) | Post COGS, revenue, VAT, AR receipt entries |
| `inventory` | `accounting` | `AccountingFacade` (sync, same TX) | Post stock adjustment gain/loss entries |
| `hrm` | `accounting` | `AccountingFacade` (sync, same TX) | Post payroll expense & payable entry |
| Any module | `identity` | `AuditLogEvent` (Spring Event) | Append immutable audit trail on critical actions |
| `reporting` | All read tables | Dedicated read-only query repos | Fast SQL/CTE aggregations for dashboards & Excel/PDF |

**Acyclic Rule:** `accounting` and `inventory` MUST NOT depend on `sales` or `purchasing`. They store only generic references (`reference_type`, `reference_id`, `reference_no`).

---

## 4. Infrastructure Topology (`infra/docker-compose.yml`)

```text
┌────────────────┐       ┌──────────────────────────────────┐
│  React + AntD  │──────►│    Spring Boot 3 (gnurt-erp)     │
│  (Vite :5173)  │ HTTP  │            (:8080)               │
└────────────────┘ /api  └───┬────────────┬────────────┬────┘
                             │            │            │
                      ┌──────▼─────┐ ┌────▼────┐ ┌─────▼─────┐
                      │ PostgreSQL │ │  Redis  │ │   MinIO   │
                      │   (:5432)  │ │ (:6379) │ │  (:9000)  │
                      └────────────┘ └─────────┘ └───────────┘
```

- **PostgreSQL 16:** Primary transactional database (ACID, Flyway, `NUMERIC(19,4)`, `FOR UPDATE` row locking).
- **Redis 7:** JWT refresh/denylist cache, short-lived dashboard KPI cache, rate limiting (and future distributed locks/queues).
- **MinIO:** Stores uploaded attachments (supplier invoices, receipts, product images, employee docs, generated PDFs).

---

## 5. High-Level Frontend Structure (`frontend/`)

```text
frontend/src/
├── app/                   # Router, AntD ConfigProvider theme, QueryClient, AuthProvider
├── api/                   # Axios instance (JWT + refresh interceptor), generated/typed API clients
├── components/            # Reusable ERP building blocks (DataTable, StatusTag, PermissionGate, DocumentHeaderBar, MoneyInput)
├── layouts/               # MainErpLayout (collapsible sidebar, branch selector, breadcrumb, user menu)
├── modules/
│   ├── auth/
│   ├── dashboard/
│   ├── identity/
│   ├── masterdata/
│   ├── purchasing/
│   ├── inventory/
│   ├── sales/
│   ├── accounting/
│   ├── hrm/
│   └── reports/
├── stores/                # Zustand (authStore, uiStore)
└── utils/                 # currency.ts, date.ts, errorHandler.ts, download.ts
```

---

## 6. Concurrency, Locking & Audit Strategy
- **Stock Allocation/Issue Race Condition:** Lock target `stock_balances` rows using `SELECT ... FOR UPDATE` ordered deterministically by `(warehouse_id ASC, product_id ASC)` to eliminate deadlocks.
- **Document Edit Conflict:** Use JPA `@Version` (`version BIGINT NOT NULL DEFAULT 0`) on all mutable document headers (`purchase_orders`, `sales_orders`, `stock_transfers`, `invoices`, etc.). Return HTTP `409 Conflict` on stale update.
- **Audit Trail:**
  - Row-level: `created_at`, `created_by`, `updated_at`, `updated_by`.
  - Event-level: `audit_logs` table storing `actor_id`, `action`, `entity_type`, `entity_id`, `entity_no`, `before_json`, `after_json`, `ip_address`, `created_at`.
- **Idempotency:** Payment/posting endpoints accept optional `Idempotency-Key` header (stored in DB or Redis) to prevent duplicate double-clicks from posting twice.
