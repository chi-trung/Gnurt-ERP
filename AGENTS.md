# AGENTS.md — Coding Contract for `gnurt-erp`

This file defines mandatory rules for any AI coding agent or developer working on `gnurt-erp`. Read the relevant file in `docs/` before writing code for any module.

## 1. Architecture Rules
- **Repository:** Monorepo (`infra/`, `backend/`, `frontend/`, `docs/`).
- **Backend Style:** **Modular Monolith** with pragmatic **Clean Architecture** inside each module (`api/`, `application/`, `domain/`, `infrastructure/`).
- **Cross-Module Boundary:**
  - Never inject another module's `Repository` or import its JPA `@Entity` directly.
  - Communicate across modules only through the target module's public `api` facade/service interface (e.g., `inventory.api.InventoryFacade`) or Spring domain events (`ApplicationEventPublisher`) when decoupling is cleaner.
  - For operations that must be atomic (e.g., confirming a Delivery Order + posting stock ledger + creating COGS journal entry), keep them inside a **single `@Transactional` boundary** using synchronous facade calls.
- **No Premature Microservices:** Keep everything in one Spring Boot deployable until the full roadmap is stable.

## 2. Financial & Inventory Invariants (NEVER Violate)
1. **Exact Arithmetic:** All monetary values, unit costs, tax rates, discounts, and quantities MUST use `BigDecimal` in Java and `NUMERIC(19, 4)` in PostgreSQL (tax/discount rates may use `NUMERIC(7, 4)`). Never use `float` or `double`.
2. **Rounding Rule:** Standard rounding mode is `RoundingMode.HALF_UP`, scale `2` for currency display/invoice totals (or `0` for VND if configured), scale `4` for unit prices/costs and quantities.
3. **No Negative Stock:** Available stock (`on_hand - reserved`) must never go below `0` during reservation or delivery confirmation (unless a future branch setting explicitly allows it — default is strictly disallowed).
4. **Immutable Posted Records:** Once a business document reaches `APPROVED`, `POSTED`, `RECEIVED`, `DELIVERED`, or `PAID`, it MUST NOT be edited or hard-deleted. Corrections happen strictly through reversal documents (`Credit Note`, `Sales Return`, `Adjustment`, or `Reversal Journal Entry`).
5. **Double-Entry Balance:** Every `journal_entry` MUST satisfy `SUM(debit) == SUM(credit)` and have at least 2 lines, with both sides `> 0`. Enforce this check in application domain logic before saving.
6. **Immutable Stock Ledger:** `stock_ledger` is append-only. `stock_balances` is a materialized current state updated atomically inside the same transaction as the ledger insert.
7. **Concurrency Safety:**
   - Use **Optimistic Locking** (`@Version`) on master/document headers and balance records where concurrent edits occur.
   - Use **Pessimistic Locking** (`PESSIMISTIC_WRITE` / `SELECT ... FOR UPDATE`) on `stock_balances` rows (always ordered by `(warehouse_id, product_id)` to prevent deadlocks!) when reserving or issuing stock.

## 3. Database & Flyway Rules
- Every schema change MUST be a new versioned Flyway migration in `backend/src/main/resources/db/migration/`:
  - Naming: `V{number}__{short_snake_description}.sql` (e.g., `V1__init_identity.sql`, `V2__init_masterdata.sql`).
- Never modify an already-applied migration file; create a new migration instead.
- Set `spring.jpa.hibernate.ddl-auto=validate` (never `update` or `create-drop` in main config).
- Every table uses `snake_case` plural names (`sales_orders`, `sales_order_lines`).
- Every core table includes audit columns: `created_at TIMESTAMPTZ`, `updated_at TIMESTAMPTZ`, `created_by UUID`, `updated_by UUID`.
- All timestamps are stored in UTC (`TIMESTAMPTZ`).
- Document numbers (`PO-2026-00001`, `SO-2026-00001`, etc.) MUST be generated atomically via a dedicated `document_sequences` table or PostgreSQL sequence — never `SELECT MAX(id) + 1`.

## 4. API & Security Rules
- Prefix all endpoints with `/api/v1/`.
- Return the standard response envelope documented in `docs/04-api-conventions.md`.
- Never expose JPA entities directly from controllers; always use DTOs mapped with **MapStruct**.
- Validate every request DTO with Jakarta Bean Validation (`@Valid`, `@NotNull`, `@Positive`, etc.).
- Every non-public endpoint MUST declare `@PreAuthorize("hasAuthority('module:resource:action')")` matching `docs/01-domain-overview.md`.
- Never swallow exceptions. Throw domain-specific exceptions extending `AppException(ErrorCode, message)` and handle them in `GlobalExceptionHandler`.
- Do NOT log passwords, JWT tokens, or PII secrets.

## 5. Frontend Rules (`React + Vite + TS`)
- Strict TypeScript (`strict: true`); avoid `any`.
- Server state goes through **TanStack Query**; client auth/UI state goes through **Zustand**.
- Reuse shared layout/components (`DataTable`, `DocumentHeaderBar`, `StatusIndicator`, `PermissionGate`, `CurrencyText`, `ConfirmActionDialog`, `BulkActionBar`, `ApprovalTimeline`).
- All action buttons (Create, Edit, Approve, Post, Cancel, Delete) must respect both **RBAC permission** and **document state** — hide or disable invalid actions on the client (and always re-enforce on the backend!).
- **Anti-AI-Slop Enterprise Aesthetic:** Follow `docs/05-frontend-spec.md` strictly (tight `2px–4px` border radius, hairline `1px` borders, dot+text status instead of pastel pills, tabular numerals, neutral palette with 1 restrained accent color, no marketing hero landing page).
- **Mandatory Safety Confirmations:** Every destructive or state-finalizing action (`Cancel`, `Reject`, `Delete`, `Deactivate`, `Post`, `Reverse`, `Close Period`, `Bulk Approve/Cancel`) MUST open a confirmation dialog summarizing impact; `Reject`, `Cancel`, `Reverse`, and `Stock Adjustment` require a non-empty **reason**.
- **Layout Integrity:** Prevent broken layouts and page-level horizontal scroll at `1024px`, `1280px`, `1440px`, and `1920px`. Use `min-w-0` on flex/grid children, truncate long text with tooltips, and keep horizontal scrolling strictly inside table containers with pinned key/action columns.
- Format money/dates using centralized utilities (`Intl.NumberFormat` / `dayjs`).

## 6. Testing & Verification Rules
- Build **one vertical slice / phase at a time** per `docs/06-roadmap.md`.
- Do not consider a phase done until:
  - Backend compiles and tests pass (`./mvnw test`).
  - Frontend typechecks and builds (`pnpm typecheck` / `pnpm build`).
  - Flyway migrations run cleanly from an **empty** PostgreSQL database.
  - Seed data loads idempotently.
  - Critical invariants have automated tests (e.g., Moving Average Cost recalculation, concurrent stock issue preventing negative stock, balanced journal entry enforcement, illegal state transition rejection).

## 7. Working Style
- Keep code simple, readable, and idiomatic Java 21 / Spring Boot 3.
- Prefer small, cohesive classes over giant "God Services".
- Document non-obvious business formulas in brief code comments referencing `docs/02-business-flows.md`.
- Never leave fake hardcoded dashboard numbers once the corresponding real endpoint exists.

## 8. Git, GitHub Issues & PR/MR Rules (Mandatory)
- Track all work in **GitHub Issues** (no Jira). Conventions follow the `course-qa-agent` standard (adapted to `(#N)` GitHub Issue keys) — see full spec & regex in `docs/07-git-workflow.md`.
- **1 User Story = 2 Parallel Branches (`course-qa-agent` rule):** Every `type:feat` User Story MUST have:
  1. `features/Design_<PascalCaseSummary>` → design doc under `docs/design/issue-<N>-<slug>.md`, PR `[Feature] docs(design): <summary> (#<issue-number>)` (`Refs #<N>`).
  2. `features/Implementation_<PascalCaseSummary>` → code/migrations/tests, PR `[Feature] feat(<scope>): <summary> (#<issue-number>)` (`Closes #<N>`).
  - Do NOT merge one branch into the other; cross-link both PRs. (`chore`/`infra` and `hotfix/Bug_<PascalCaseSummary>` need 1 branch unless changing a contract.)
- **Commit format (Conventional Commits):** `<type>(<scope>): <imperative summary> (#<issue-number>)`
  - Allowed types: `feat`, `fix`, `refactor`, `perf`, `test`, `docs`, `chore`, `style`, `ci`.
  - Allowed scopes: module names (`identity`, `masterdata`, `inventory`, `purchasing`, `sales`, `accounting`, `hrm`, `reporting`, `shared`, `db`, `migrations`), UI scopes (`ui`, `layout`, `auth-ui`, `sales-ui`, ...), or `infra`/`ci`/`docs`/`deps`/`brand`.
- **PR/MR Title format:** `[<Tag>] <type>(<scope>): <imperative summary> (#<issue-number>)` where `<Tag>` is one of `Feature`, `Fix`, `Refactor`, `Docs`, `Test`, `Chore`, `Build`.
- **PR/MR Body & Merge:** Follow `.github/pull_request_template.md` exactly (`**Definition of Done**` → `**Review Checklist**` → `**Test Coverage**` → `**Change Description**` → `**Related Tasks / Issues**` with `Closes #<issue-number>`). Merge via **Squash and Merge**, then delete branch.
- **Contract sync:** Any PR changing API routes, DTOs, or error codes MUST update `docs/04-api-conventions.md` in the same PR.
