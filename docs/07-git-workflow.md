# 07 — Git, GitHub Issues & PR/MR Workflow (`gnurt-erp`)

We manage all tasks, bugs, and milestones directly in **GitHub Issues & Pull Requests** (no Jira).  
Branch, PR title, and PR body conventions follow the **FSoft / `course-qa-agent` standard**, adapted to use **GitHub Issue numbers `(#N)`** instead of Jira keys.

---

## 1. Branching Strategy & Naming Rules (Mandatory)

### Protected Branches
- **`main`** — Always deployable, green CI. Direct pushes are forbidden; changes merge via PR/MR only.
- **`develop`** — Optional integration branch (recommended once FE & BE run in parallel).

### Branch Name Format
```text
<category>/<Kind>_<PascalCaseSummary>
```
| Category & Kind | When to Use | Example |
| --- | --- | --- |
| `features/Implementation_<Name>` | New feature, API, migration, UI screen, refactor, chore | `features/Implementation_ReactEnterpriseShell` |
| `features/Design_<Name>` | API/UI/Architecture design docs (parallel to impl branch) | `features/Design_SalesOrderReservationApi` |
| `hotfix/Bug_<Name>` | Bug fixes and urgent patches | `hotfix/Bug_MacRoundingScale` |

### Strict Rules — 1 User Story = 2 Parallel Branches (`course-qa-agent` rule)
Every feature **User Story** (`type:feat`) MUST have **2 parallel branches** branched from `main` (do NOT merge one into the other; cross-link both PRs in each other's `Change Description` / `Attachments`):
1. **Design Branch:** `features/Design_<PascalCaseSummary>` → PR title `[Feature] docs(design): <summary> (#<issue-number>)`
   - Adds the API / DB / UI design doc under `docs/design/issue-<N>-<slug>.md` (request/response examples, edge cases, errors, layout flow, RBAC, confirmation/bulk rules).
2. **Implementation Branch:** `features/Implementation_<PascalCaseSummary>` → PR title `[Feature] feat(<scope>): <summary> (#<issue-number>)`
   - Contains the code, migrations, tests, and UI matching the design doc.

*(Small chores/infra tasks and `hotfix/Bug_<Name>` fixes need only 1 branch unless they also modify an API/UI contract.)*

- **Regex rule:** `^(features\/(Implementation|Design)|hotfix\/Bug)_[A-Z][A-Za-z0-9]+$`
- **Formatting rules:**
  - ASCII only, PascalCase after `_`, no spaces, no Vietnamese accents, no hyphens inside `<Name>`.
  - Keep `<Name>` concise (`2–5 words`, max ~40 chars).

### Standard Lifecycle Flow (User Story)
```text
GitHub Issue (#N)
  ├── Branch 1: features/Design_<Name>         → docs/design/issue-<N>-<slug>.md
  │                                               → PR: [Feature] docs(design): ... (#N)   (Refs #N)
  └── Branch 2: features/Implementation_<Name> → code + migrations + tests
                                                  → PR: [Feature] feat(<scope>): ... (#N)  (Closes #N)
  → Cross-link Design PR ↔ Implementation PR in both descriptions
  → CI green + Review Checklist verified
  → Squash and Merge both → Delete remote & local branches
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
| Type | PR Tag | When to Use |
| --- | --- | --- |
| `feat` | `[Feature]` | New business capability, API endpoint, DB migration, or UI screen |
| `fix` | `[Fix]` | Bug fix (wrong math, broken layout, race condition, auth error) |
| `refactor` | `[Refactor]` | Structural change without changing external behavior |
| `perf` | `[Refactor]` / `[Feature]` | Query/index optimization, render optimization |
| `test` | `[Test]` | Adding or updating unit/integration/concurrency tests |
| `docs` | `[Docs]` | Documentation (`docs/`, `README.md`, `AGENTS.md`) |
| `chore` | `[Chore]` | Build scripts, dependencies, Docker, formatting |
| `style` | `[Refactor]` | CSS/token/formatting changes with zero logic impact |
| `ci` | `[Build]` / `[Chore]` | GitHub Actions workflows, Dockerfiles, deployment specs |

### Allowed Scopes
- Backend modules: `identity`, `masterdata`, `inventory`, `purchasing`, `sales`, `accounting`, `hrm`, `reporting`, `shared`, `db`, `migrations`
- Frontend: `ui`, `layout`, `auth-ui`, `table`, `forms` (or module name like `sales-ui`, `purchasing-ui`)
- Repo/Infra: `infra`, `ci`, `docs`, `deps`, `brand`

---

## 3. PR / MR Title Format (Mandatory)
```text
[<Tag>] <type>(<scope>): <imperative summary> (#<issue-number>)
```
- **Regex rule:** `^\[(Feature|Fix|Refactor|Docs|Test|Chore|Build)\] (feat|fix|refactor|perf|test|docs|chore|style|ci)\([a-z0-9-]+\)!?: [a-z0-9].+ \(#[0-9]+\)$`
- **Allowed `<Tag>`:** `[Feature]`, `[Fix]`, `[Refactor]`, `[Docs]`, `[Test]`, `[Chore]`, `[Build]`
- **Rules:**
  - Start `<imperative summary>` with a lowercase verb (`add`, `build`, `implement`, `fix`, `prevent`, `remove`, `scope`).
  - No trailing period (`.`).
  - Always end with `(#<issue-number>)` matching the linked GitHub Issue.

| Good PR / MR Title | Bad PR / MR Title |
| --- | --- |
| `[Feature] feat(layout): scaffold react enterprise shell (#3)` | `Setup frontend` |
| `[Fix] fix(inventory): lock stock balances in sorted order (#7)` | `fix bug #7` |
| `[Refactor] refactor(ui): remove unused components (#19)` | `[Refactor] Removed dead code.` |
| `[Chore] chore(infra): provision local docker-compose stack (#1)` | `Update docker-compose.yml` |

---

## 4. PR / MR Body Structure (Mandatory)
Every PR/MR uses `.github/pull_request_template.md` with these exact 5 sections separated by `---`:
1. **`**Definition of Done**`** — checklist of completion, lint, tests, secrets, docs, CI, review.
2. **`**Review Checklist**`** — issue link, PR title convention, Modular Monolith/SOLID, error handling, API consistency, clean git history, no dead code, no regression/layout breakage.
3. **`**Test Coverage**`** — exact unit/integration test command + result counts, and manual verification results (including viewport checks for UI PRs).
4. **`**Change Description**`** — `Design:` link (or `N/A`) + structured bullet summary of changes.
5. **`**Related Tasks / Issues**`** — `Closes #<issue-number>` (or `Refs #<issue-number>` for partial work).

**Merge Method:** **Squash and Merge** → delete merged branch immediately.

---

## 5. GitHub Issues Convention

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
