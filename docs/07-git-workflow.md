# 07 — Git, GitHub Issues & PR Workflow (`gnurt-erp`)

We manage all tasks, bugs, and milestones directly in **GitHub Issues & Pull Requests** (no Jira).

---

## 1. Branching Strategy
- **`main`** — Always deployable, green CI. Direct pushes are forbidden; changes merge via PR only.
- **`develop`** — Optional integration branch (recommended once FE & BE run in parallel).
- **Working branches** (always reference a GitHub Issue number!):
  - Format: `<type>/<issue-number>-<short-kebab-description>`
  - Examples:
    - `feat/12-sales-order-reservation`
    - `fix/27-mac-rounding-scale`
    - `docs/4-git-workflow-rules`
    - `refactor/31-inventory-locking-order`
    - `chore/2-docker-compose-infra`

---

## 2. Conventional Commits (Mandatory)

Format:
```text
<type>(<scope>): <imperative summary> (#<issue-number>)

[optional body explaining WHY, invariants touched, or trade-offs]

[optional footer: Closes #<issue-number> | BREAKING CHANGE: ...]
```

### Allowed Types
| Type | When to Use |
| --- | --- |
| `feat` | New business capability, API endpoint, DB migration, or UI screen |
| `fix` | Bug fix (wrong math, broken layout, race condition, auth error) |
| `refactor` | Structural change without changing external behavior |
| `perf` | Query/index optimization, render optimization |
| `test` | Adding or updating unit/integration/concurrency tests |
| `docs` | Documentation (`docs/`, `README.md`, `AGENTS.md`) |
| `chore` | Build scripts, dependencies, CI, Docker, formatting |
| `style` | CSS/token/formatting changes with zero logic impact |
| `ci` | GitHub Actions workflows |

### Allowed Scopes
- Backend modules: `identity`, `masterdata`, `inventory`, `purchasing`, `sales`, `accounting`, `hrm`, `reporting`, `shared`, `db`
- Frontend: `ui`, `layout`, `auth-ui`, `table`, `forms` (or module name like `sales-ui`, `purchasing-ui`)
- Repo/Infra: `infra`, `ci`, `docs`, `deps`

### Good vs Bad Examples
- Good: `feat(sales): reserve stock on sales order approval (#18)`
- Good: `fix(inventory): lock stock_balances in sorted order to prevent deadlock (#34)`
- Good: `feat(sales-ui): add bulk approval confirmation modal on SO list (#41)`
- Good: `chore(db): add V4 purchasing migration for po and grn tables (#15)`
- Bad: `update code`, `fix bug`, `done phase 2`, `wip`

---

## 3. GitHub Issues Convention

### Milestones (map 1-to-1 with `docs/06-roadmap.md`)
- `Phase 0: Bootstrap & Infra`
- `Phase 1: Identity, RBAC & Master Data`
- `Phase 2: Inventory & Purchasing (P2P)`
- `Phase 3: Sales (O2C) & Accounting`
- `Phase 4: Dashboard, Approvals & Exports`
- `Phase 5: HRM & Payroll`
- `Phase 6: Seed Data & Polish`

### Standard Labels
- **Type:** `type:feat`, `type:bug`, `type:refactor`, `type:test`, `type:docs`, `type:chore`
- **Area:** `area:backend`, `area:frontend`, `area:db`, `area:infra`
- **Priority:** `prio:p0-critical`, `prio:p1-high`, `prio:p2-normal`
- **Status:** `status:blocked`, `status:needs-review`

### Linking Rule
- Every PR MUST link an issue in the description using `Closes #<id>` (or `Refs #<id>` for partial work).
- Every commit belonging to an issue includes `(#<id>)` at the end of the subject line.

---

## 4. Pull Request Rules
- **PR Title** must follow Conventional Commits: `feat(inventory): implement moving average cost (#22)`.
- **Keep PRs focused:** One vertical slice or one logical task per PR (avoid giant 80-file PRs).
- **FE/BE Contract Sync:** If a PR changes any endpoint, DTO field, or error code, update `docs/04-api-conventions.md` in the same PR.
- **Required Checks before Merge:**
  - Backend: `./mvnw test` passes + Flyway runs cleanly on empty DB.
  - Frontend: typecheck + build pass + no horizontal overflow / broken layout at `1280px` & `1440px`.
  - Use **Squash and Merge** to keep `main` history clean and linear.
