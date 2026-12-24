# 07 — Git, GitHub Issues & PR Workflow (`gnurt-erp`)

We manage all tasks, bugs, and milestones directly in **GitHub Issues & Pull Requests** (no Jira).

---

## 1. Branching Strategy & Naming Rules (Mandatory)

### Protected Branches
- **`main`** — Always deployable, green CI. Direct pushes are forbidden; changes merge via PR/MR only.
- **`develop`** — Optional integration branch (recommended once FE & BE run in parallel).

### Branch Name Format
```text
<type>/<issue-number>-<short-kebab-description>
```
- **Regex rule:** `^(feat|fix|refactor|perf|test|docs|chore|style|ci|hotfix)\/[0-9]+-[a-z0-9]+(-[a-z0-9]+)*$`
- **Strict rules:**
  - Lowercase ASCII only, words separated by hyphens (`-`).
  - No spaces, underscores (`_`), Vietnamese accents, slashes inside description, or uppercase letters.
  - Keep `<short-kebab-description>` concise (`2–5 words`, max ~40 chars).
  - Every working branch MUST include its GitHub Issue number.
  - One branch = one Issue = one PR/MR.

| Good Branch Name | Bad Branch Name | Why Bad? |
| --- | --- | --- |
| `feat/3-react-enterprise-shell` | `feature/ui` | Missing issue number & vague |
| `feat/11-sales-order-reservation` | `feat/11_SalesOrder` | Underscore + uppercase |
| `fix/27-mac-rounding-scale` | `fix-bug` | Missing type slash & issue number |
| `chore/1-docker-compose-infra` | `trung/setup-docker` | Uses username instead of type + issue |
| `hotfix/45-block-negative-stock` | `hotfix/fix khan cap` | Spaces, non-standard wording |

### Standard Lifecycle Flow
```text
GitHub Issue (#N)
  → git checkout main && git pull
  → git checkout -b <type>/<N>-<slug>
  → Commit(s) with Conventional Commits + (#N)
  → git push -u origin <branch>
  → Open PR/MR (exact title format + "Closes #N")
  → CI green + Review checklist verified
  → Squash and Merge → Delete remote & local branch
```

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

## 4. Pull Request / Merge Request (PR/MR) Rules

### PR / MR Title Format (Mandatory)
```text
<type>(<scope>): <imperative summary> (#<issue-number>)
```
- **Regex rule:** `^(feat|fix|refactor|perf|test|docs|chore|style|ci|hotfix)\([a-z0-9-]+\)!?: [a-z0-9].+ \(#[0-9]+\)$`
- **Rules:**
  - Start `<imperative summary>` with a lowercase verb (`add`, `build`, `implement`, `fix`, `prevent`, `enforce`, `configure`).
  - No trailing period (`.`).
  - Keep title ≤ 72 characters (excluding `(#N)` if tight).
  - Always end with `(#<issue-number>)` matching the linked issue.
  - Use `!` before `:` only for breaking API/schema changes (e.g., `feat(sales)!: rename order status enum (#52)`).

| Good PR / MR Title | Bad PR / MR Title | Why Bad? |
| --- | --- | --- |
| `feat(layout): scaffold react enterprise shell (#3)` | `Setup frontend` | No type, scope, or issue key |
| `feat(inventory): add moving average cost engine (#7)` | `feat(inv): Added MAC.` | Invalid scope, past tense, trailing period, no key |
| `fix(sales): prevent negative stock on delivery (#12)` | `Fix bug #12` | Missing conventional format & scope |
| `chore(infra): configure docker-compose services (#1)` | `Update docker-compose.yml` | Describes file instead of intent |

### PR / MR Hygiene & Merge Rules
- **Description MUST include** `Closes #<issue-number>` (or `Refs #<issue-number>` for partial stacked work) using `.github/pull_request_template.md`.
- **Keep PRs focused:** One vertical slice or one logical issue per PR (avoid giant 80-file PRs).
- **FE/BE Contract Sync:** If a PR changes any endpoint, DTO field, or error code, update `docs/04-api-conventions.md` in the same PR.
- **Required Checks before Merge:**
  - Backend: `./mvnw test` passes + Flyway runs cleanly on empty DB.
  - Frontend: typecheck + build pass + no horizontal overflow / broken layout at `1024px`, `1280px`, `1440px`, and `1920px`.
- **Merge Method:** **Squash and Merge** (the PR title becomes the final commit on `main`!) → delete merged branch immediately.
