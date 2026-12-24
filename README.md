# gnurt-erp

[![CI](https://github.com/chi-trung/Gnurt-ERP/actions/workflows/ci.yml/badge.svg)](https://github.com/chi-trung/Gnurt-ERP/actions/workflows/ci.yml)

> Full-featured **Modular Monolith ERP** for a multi-warehouse commercial & distribution enterprise — built with **Java 21 + Spring Boot 3**, **React + TypeScript + shadcn/ui + Tailwind CSS**, **PostgreSQL**, and **Docker**.

## Why This Project Exists
`gnurt-erp` models real enterprise operations end-to-end instead of isolated CRUD screens. Every business action across Purchasing, Sales, Inventory, and Accounting is connected through strict state machines, ACID transactions, optimistic locking, and automated double-entry journal postings.

## Tech Stack

| Layer | Technology |
| --- | --- |
| **Backend** | Java 21 LTS, Spring Boot 3.x, Spring Security (JWT + RBAC), Spring Data JPA, Flyway, MapStruct, SpringDoc OpenAPI, Apache POI, OpenHTMLtoPDF |
| **Frontend** | React 18/19, Vite, TypeScript, shadcn/ui, Tailwind CSS, TanStack Table v8, TanStack Query, React Hook Form, Zod, Axios, Zustand, lucide-react, Recharts, Day.js |
| **Database & Infra** | PostgreSQL 16, Redis 7, MinIO (S3-compatible object storage), Docker Compose |
| **Testing** | JUnit 5, Mockito, Testcontainers (PostgreSQL), Vitest |

## Planned Repository Structure (Monorepo)

```text
gnurt-erp/
├── docs/                  # Single source of truth: architecture, domain, flows, ERD, API, UI, roadmap
├── infra/                 # docker-compose.yml (postgres, redis, minio)
├── backend/               # Spring Boot 3 Modular Monolith (Java 21, Maven Wrapper)
├── frontend/              # React + Vite + TypeScript + Ant Design v5
├── AGENTS.md              # Engineering contract for AI coding agents
└── README.md
```

## Core Modules

1. **Identity & Access (`identity`)** — Auth (JWT access + refresh), Users, Departments, Roles, granular Permissions (`module:resource:action`), Audit Log.
2. **Master Data (`masterdata`)** — Company/Branches, Warehouses, Categories, Units of Measure (UoM), Products/SKUs, Customers, Suppliers, Taxes, Chart of Accounts.
3. **Purchasing / P2P (`purchasing`)** — Purchase Requisition (`PR`) → Purchase Order (`PO`) → Goods Receipt Note (`GRN`) → Supplier Bill → Payment (`AP`).
4. **Inventory (`inventory`)** — Real-time stock balance (on-hand, reserved, available), Stock Ledger (immutable movement log), Moving Average Costing, Transfers, Stock Counts/Adjustments.
5. **Sales / O2C (`sales`)** — Quotation (`QT`) → Sales Order (`SO`) → Delivery Order (`DO`) → Sales Invoice → Customer Receipt (`AR`), Sales Returns.
6. **Accounting / GL (`accounting`)** — Automated double-entry Journal Entries triggered by stock/billing/payment events, General Ledger, Trial Balance, AR/AP Aging, P&L Report.
7. **HRM (`hrm`)** — Employees, Attendance, Leave Requests, Payroll Run (Phase 5).
8. **Reporting (`reporting`)** — Executive KPI dashboard, Excel/PDF exports.

## Documentation Index

Read in this order before implementing:

1. [`AGENTS.md`](AGENTS.md) — Non-negotiable engineering rules & coding invariants.
2. [`docs/00-architecture.md`](docs/00-architecture.md) — Modular Monolith + Clean Architecture layering, package structure, cross-module rules.
3. [`docs/01-domain-overview.md`](docs/01-domain-overview.md) — Enterprise model, glossary, roles, RBAC permission matrix.
4. [`docs/02-business-flows.md`](docs/02-business-flows.md) — P2P, O2C, Inventory costing formula, State Machines, Double-Entry posting matrix.
5. [`docs/03-database-erd.md`](docs/03-database-erd.md) — Database conventions, Mermaid ERD, full table & constraint specification.
6. [`docs/04-api-conventions.md`](docs/04-api-conventions.md) — REST contract, error format, pagination, JWT flow, endpoint catalog.
7. [`docs/05-frontend-spec.md`](docs/05-frontend-spec.md) — Enterprise design system (anti-AI-slop), confirmation & bulk action rules, layout integrity, page templates.
8. [`docs/06-roadmap.md`](docs/06-roadmap.md) — Phased vertical slices, Definition of Done, test checklist, seed data plan.
9. [`docs/07-git-workflow.md`](docs/07-git-workflow.md) — Conventional Commits, GitHub Issues, branching & PR rules.

## Demo Accounts (Target Seed)

| Role | Email | Password |
| --- | --- | --- |
| System Admin | `admin@gnurt-erp.local` | `Admin@123456` |
| Director / Approver | `director@gnurt-erp.local` | `Erp@123456` |
| Sales Staff | `sales@gnurt-erp.local` | `Erp@123456` |
| Warehouse Keeper | `warehouse@gnurt-erp.local` | `Erp@123456` |
| Accountant | `accountant@gnurt-erp.local` | `Erp@123456` |
| Purchasing Officer | `purchasing@gnurt-erp.local` | `Erp@123456` |
