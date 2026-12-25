# gnurt-erp

[![CI](https://github.com/chi-trung/Gnurt-ERP/actions/workflows/ci.yml/badge.svg)](https://github.com/chi-trung/Gnurt-ERP/actions/workflows/ci.yml)

> Full-featured **Modular Monolith ERP** for **Gnurt Distribution Co., Ltd.** (B2B IT & office equipment distribution across 2 branches & 3 warehouses) — built with **Java 21 + Spring Boot 3**, **React + TypeScript + Tailwind CSS**, **PostgreSQL 16**, **Redis 7**, **MinIO**, and **Docker**.

## Architecture

```mermaid
flowchart LR
  UI["React 19 + Vite + TS\n(VI/EN, Inter, Recharts)"] -->|"/api/v1 (JWT + Refresh)"| API["Spring Boot 3\nModular Monolith"]
  subgraph API
    ID["identity\n(Auth, RBAC, Audit)"]
    MD["masterdata\n(Products, Partners, CoA)"]
    PO["purchasing\n(PR, PO, Bill)"]
    SO["sales\n(QT, SO, Invoice, Return)"]
    INV["inventory\n(MAC, Ledger, GRN, DO)"]
    ACC["accounting\n(GL, JE, AR/AP, Reports)"]
    HRM["hrm\n(Staff, Leave, Payroll)"]
  end
  API --> PG[("PostgreSQL 16\nACID + FOR UPDATE")]
  API --> RD[("Redis 7")]
  API --> S3[("MinIO\n(S3 Objects)")]
```

## Key Engineering Highlights

- **Modular Monolith + Pragmatic Clean Architecture:** Modules communicate strictly through public `api/` facades (single `@Transactional` boundary for atomic stock + COGS + GL postings) and Spring domain events (`AuditLogEvent`).
- **Financial & Inventory Invariants:** `BigDecimal` / `NUMERIC(19, 4)` arithmetic, `CHECK (on_hand >= reserved >= 0)`, deadlock-free pessimistic locking (`SELECT ... FOR UPDATE` sorted by `(warehouse_id, product_id)`), append-only `stock_ledger`, Moving Average Cost (MAC), and balanced double-entry Journal Entries (`SUM(debit) == SUM(credit)`).
- **Automated CI/CD & Governance:** GitHub Actions validates `course-qa-agent` branch/PR naming conventions, runs Java 21 + Testcontainers PostgreSQL integration tests, runs Frontend TypeScript typecheck + Vitest + Vite build, and **auto Squash-Merges** green PRs to `main`.
- **Mature Bilingual Enterprise UI (`VI | EN`):** 29 operational screens, deep-navy sidebar, 5-tier executive Dashboard with live 3-lane workflow progress pipelines & Recharts, `Ctrl+K` Command Palette, Branch switcher dropdown, `SlideOverDrawer` notifications panel, `ConfirmActionDialog` (required reasons & typed period close), and `BulkActionBar` (eligible/skipped breakdown, max batch 50).

## Tech Stack

| Layer | Technology |
| --- | --- |
| **Backend** | Java 21 LTS, Spring Boot 3.5, Spring Security (JWT + RBAC), Spring Data JPA, Flyway, MapStruct, SpringDoc OpenAPI, Testcontainers |
| **Frontend** | React 19, Vite 6, TypeScript (`strict`), Tailwind CSS v4, TanStack Table v8, TanStack Query v5, Axios, Zustand, Recharts, Vitest |
| **Database & Infra** | PostgreSQL 16, Redis 7, MinIO (`elestio/minio`), Nginx, Docker Compose, GitHub Actions |

## Quick Start (Local Development)

### 1. Start Infrastructure
```bash
cp infra/.env.example infra/.env
docker compose -f infra/docker-compose.yml up -d
```

### 2. Run Backend (`:8080`) with 6-month Demo Data
```bash
cd backend
SPRING_PROFILES_ACTIVE=demo DB_PASSWORD=gnurt_local_dev ./mvnw spring-boot:run
# Health:  http://localhost:8080/actuator/health
# Swagger: http://localhost:8080/swagger-ui.html
```

### 3. Completed Modules & Reporting Features
- **Identity & Master Data:** JWT Auth + refresh rotation, RBAC (7 roles, 47 permissions), immutable Audit Logs, Branches/Warehouses/Categories/UoM/Tax/CoA, Products (Apache POI `.xlsx` import/export + field-level `standardCost` masking), Customers & Suppliers.
- **Inventory & Purchasing (P2P):** Deadlock-free `SELECT ... FOR UPDATE` stock reservation, Moving Average Cost (MAC), append-only `stock_ledger`, Stock Transfers & Adjustments (with approval + GL postings), PR → PO → GRN (partial receipt + over-receiving guard + GRNI `DR 1200 / CR 2020`) → Supplier Bill (`DR 2020 + DR 1310 / CR 2010`).
- **Sales (O2C), Accounting & HRM:** QT → SO (credit limit + reservation) → DO (COGS) → Sales Invoice → Sales Return, Fiscal Periods, Double-Entry Journal Engine (`SUM(debit) == SUM(credit)`), Unified AR/AP Payments (`Idempotency-Key`), Trial Balance / P&L / AR & AP Aging, Employees, Attendance, Leave Requests & Payroll Runs (`DR 5110 / CR 2210 / CR 2220`).
- **Documents, Exports & Attachments:** Print-ready **PDF** (`/purchasing/orders/{id}/pdf`, `/inventory/grns/{id}/pdf`, `/inventory/dos/{id}/pdf`, `/sales/orders/{id}/pdf`, `/sales/invoices/{id}/pdf`), **Excel `.xlsx`** (`/reporting/exports/sales-summary`, `inventory-valuation`, `trial-balance`), and **MinIO S3** attachments.
- **Frontend UI (`VI | EN`):** 29 lazy-loaded operational screens (`React.lazy`), Auth Guard, collapsible accordion Sidebar with isometric brand logo & footer Sign Out, `Ctrl+K` Command Palette, `ToastHost`, `SlideOverDrawer` forms wired to real APIs, and redesigned financial bar chart.

### 4. Run Frontend (`:5173`)
```bash
cd frontend
npm install
npm run dev
```

### 5. Production Compose
```bash
docker compose -f docker-compose.prod.yml up --build -d
```

## Demo Accounts (Seeded by Identity Phase 1)

| Role | Email | Password |
| --- | --- | --- |
| System Admin | `admin@gnurt-erp.local` | `Admin@123456` |
| Director / Approver | `director@gnurt-erp.local` | `Erp@123456` |
| Sales Executive | `sales@gnurt-erp.local` | `Erp@123456` |
| Warehouse Keeper | `warehouse@gnurt-erp.local` | `Erp@123456` |
| Accountant | `accountant@gnurt-erp.local` | `Erp@123456` |
| Purchasing Officer | `purchasing@gnurt-erp.local` | `Erp@123456` |

## Documentation Index

1. [`AGENTS.md`](AGENTS.md) — Non-negotiable engineering rules & coding invariants.
2. [`docs/00-architecture.md`](docs/00-architecture.md) — Modular Monolith + Clean Architecture & cross-module rules.
3. [`docs/01-domain-overview.md`](docs/01-domain-overview.md) — Gnurt Distribution Co., Ltd. model, CoA, RBAC permission matrix.
4. [`docs/02-business-flows.md`](docs/02-business-flows.md) — P2P, O2C, MAC costing formula, State Machines, Double-Entry posting matrix.
5. [`docs/03-database-erd.md`](docs/03-database-erd.md) — PostgreSQL schema & Mermaid ERD.
6. [`docs/04-api-conventions.md`](docs/04-api-conventions.md) — REST contract, envelopes, error codes, endpoints.
7. [`docs/05-frontend-spec.md`](docs/05-frontend-spec.md) — Enterprise UI rules, confirmations, bulk actions, layout integrity.
8. [`docs/06-roadmap.md`](docs/06-roadmap.md) — Phased roadmap & Definition of Done.
9. [`docs/07-git-workflow.md`](docs/07-git-workflow.md) — `course-qa-agent` branch, commit, 2-branch User Story & PR rules.
