# 05 — Frontend Specification (`gnurt-erp`)

Stack: **React + Vite + TypeScript (`strict: true`) + TanStack Query + Axios + Zustand**  
UI Library: Ready for **`shadcn/ui` + Tailwind CSS + TanStack Table v8 + React Hook Form + Zod** *(recommended for crisp anti-AI-slop control)* — or Ant Design v5 with strictly overridden flat tokens. **Do NOT mix both libraries.**

---

## 1. Visual Direction: Mature Enterprise (Anti-AI-Slop)

Design target: **SAP Fiori / NetSuite / Stripe Dashboard / Linear / Bloomberg** — calm, dense, high-trust operational software.

### Hard Ban List (NEVER Do This)
- No overly rounded cards (`border-radius > 6px`) or floating pill-shaped buttons.
- No pastel translucent "pill badges" (e.g., light-red background + dark-red text pills repeated down every row).
- No purple/blue neon gradients, glassmorphism, glowing shadows, or heavy drop shadows (`shadow-lg`, `shadow-xl`).
- No marketing-style landing page ("text left + floating hero card right"). `/` opens directly to the corporate **Sign In** screen (or redirects straight to `/dashboard` when authenticated).
- No decorative emojis in menus, buttons, table headers, or KPI titles.
- No fake filler cards or giant empty whitespace pads in operational screens.

### Concrete Design Tokens
- **Radii:** Inputs/Buttons/Tags `2px–4px` (`rounded-sm`); Panels/Tables/Dialogs `4px–6px`; Avatar `full` or `4px`.
- **Elevation:** Flat surfaces with crisp hairline borders (`1px solid #e4e4e7`). No drop shadow except modals/popovers (`subtle 0 4px 16px rgba(15,23,42,0.08)`).
- **Color Palette (90 / 8 / 2 rule):**
  - Canvas background: `#f6f7f9`
  - Surface / Panel: `#ffffff`
  - Hairline border: `#e4e4e7` (strong border `#d4d4d8`)
  - Primary text: `#111827` | Secondary text: `#52525b` | Muted text: `#71717a`
  - Brand accent (1 restrained color): **Deep Slate Navy `#1e3a5f`** (hover `#162d4a`)
  - Semantic (used **only** for real alerts, negative numbers, and status dots):
    - Success `#15803d` | Info `#1d4ed8` | Warning `#b45309` | Danger `#b91c1c`
- **Typography:**
  - Clean sans-serif (`IBM Plex Sans` or `Inter` / system UI).
  - Compact ERP hierarchy: Page title `20px / 600`, Section title `14px / 600`, Table/Body `13px / 400`, Table header `11px–12px / 600 uppercase tracking-wide #52525b`.
  - **All numbers, money, quantities, codes (`PO-2026-00001`), and dates use `font-variant-numeric: tabular-nums`.** Codes/SKUs may use monospace (`IBM Plex Mono` / `JetBrains Mono`) at `12px`.
- **Status Indicator (`<StatusIndicator>`):**
  - Default style: **6px square/circle dot + crisp plain dark text** (e.g., `● Approved`, `● Overdue`, `● Draft`).
  - Document header variant: flat `1px` bordered rectangular tag (`rounded-[2px]`, uppercase `11px`, subtle white/off-white background — never candy pastel fills).

| Status | Dot Color | Text |
| --- | --- | --- |
| `DRAFT` | `#71717a` | Draft |
| `PENDING_APPROVAL`, `SENT` | `#1d4ed8` | Pending Approval / Sent |
| `APPROVED`, `ACCEPTED`, `CONFIRMED`, `POSTED`, `OPEN` | `#15803d` | Approved / Confirmed / Posted |
| `PARTIALLY_RECEIVED`, `PARTIALLY_DELIVERED`, `PARTIALLY_PAID` | `#b45309` | Partially ... |
| `RECEIVED`, `DELIVERED`, `PAID`, `COMPLETED`, `CLOSED` | `#0f766e` | Received / Delivered / Paid |
| `REJECTED`, `CANCELLED`, `EXPIRED`, `LOCKED`, `OVERDUE` | `#b91c1c` | Rejected / Cancelled / Overdue |

---

## 2. Main Layout Shell (`MainErpLayout`)
- **Left Sidebar (`240px` expanded / `56px` collapsed):** Grouped by business domain, showing ONLY items permitted by RBAC:
  1. `Dashboard`
  2. `Approvals` *(unified inbox with crisp numeric count badge)*
  3. `Purchasing` → Requisitions, Purchase Orders, Supplier Bills
  4. `Sales` → Quotations, Sales Orders, Delivery Orders, Sales Invoices, Sales Returns
  5. `Inventory` → Stock Balances, Stock Ledger, Goods Receipts (GRN), Transfers, Adjustments
  6. `Accounting` → Journal Entries, Payments & Receipts, Fiscal Periods, Financial Reports
  7. `HRM` → Employees, Attendance, Leave Requests, Payroll Runs
  8. `Master Data` → Products, Categories, UoMs, Taxes, Warehouses, Customers, Suppliers, Chart of Accounts
  9. `Administration` → Users, Roles & Permissions, Audit Logs, Company Settings
- **Top Header Bar (`48px` height, hairline bottom border):** Sidebar toggle, Breadcrumb, active Branch indicator, Quick Search (`Ctrl+K`), User menu (Profile, Sign Out).
- **Content Area:** Consistent outer padding (`16px–20px`), `max-w-full min-w-0` so wide tables NEVER blow out the page width.

---

## 3. Mandatory Confirmation Dialogs (UX Safety)

No critical or irreversible action executes on a single accidental click. Use shared `<ConfirmActionDialog />` with:
1. Clear action title (`Cancel Sales Order SO-2026-00012?`).
2. **Impact summary** in plain language (exact stock/accounting consequence).
3. Optional **required reason textarea** (minimum 5 characters) where audit matters.
4. Optional **typed confirmation** (document number) for highest-risk actions.
5. Disabled confirm button with loading spinner while request is in flight (prevents double-submit!).

| Action | Dialog Required | Reason Required | Confirmation Level | Example Impact Message |
| --- | :---: | :---: | --- | --- |
| Save / Edit `DRAFT` | No | No | Instant | Toast confirmation |
| Delete `DRAFT` document | **Yes** | No | Danger confirm | "This draft and all its lines will be permanently removed." |
| Submit for Approval | **Yes** | No | Standard confirm | "Document will be locked for editing while awaiting approval." |
| Approve (`PR`/`PO`/`SO`/`Adj`/`Leave`/`Payroll`) | **Yes** | Optional | Standard confirm | e.g., "Approving SO-2026-00012 will reserve 15 units in WH-HCM." |
| Reject | **Yes** | **Yes** | Danger confirm | "Document will return to Rejected state with your reason logged." |
| Cancel (`PO`/`SO`/`GRN`/`DO`/`Bill`/`Invoice`) | **Yes** | **Yes** | Danger confirm | e.g., "Cancelling releases 15 reserved units back to available stock." |
| Confirm `GRN` / `DO` | **Yes** | No | Primary confirm | "Posts immutable stock ledger movement & updates Moving Average Cost / COGS." |
| Post `Bill` / `Invoice` / `JE` / `Payment` | **Yes** | No | Primary confirm | "Posts balanced double-entry Journal Entry. Cannot be edited afterwards." |
| Reverse Posted `Journal Entry` | **Yes** | **Yes** | Danger confirm | "Creates an opposite balancing entry to neutralize JE-2026-00045." |
| Close Fiscal Period | **Yes** | **Yes** | **Type period code** (e.g. `2026-12`) | "Blocks all postings dated inside 2026-12 for every module." |
| Lock / Deactivate User or Product | **Yes** | Optional | Danger confirm | "Prevents future sign-in / selection on new documents." |
| Unsaved form navigation | **Yes** | No | Leave guard | "You have unsaved line-item changes. Discard them?" |

---

## 4. Bulk Actions & Checkbox Matrix

Only enable row selection checkboxes where real teams process records in batches. Show a sticky **`<BulkActionBar>`** whenever `selectedCount > 0`:
- Displays: `"{N} selected"` + eligible count breakdown (e.g., `"3 eligible for Approve, 1 skipped (already Approved)"`) + action buttons + `"Clear selection"`.
- Every bulk action opens `<ConfirmActionDialog />` showing **exact documents affected** and returns a **per-item result summary** (`"3 succeeded, 1 failed — view details"`).
- Cap selection per batch (e.g., max `50` rows per mutation) and clear selection after filter/page change unless user explicitly keeps it.

| Screen | Checkboxes? | Allowed Bulk Actions | Guard |
| --- | :---: | --- | --- |
| Approvals Inbox | **Yes** | Bulk Approve, Bulk Reject *(reason required)* | Only `PENDING_APPROVAL` rows; checks user permission per doc type |
| `PR` / `PO` / `SO` List | **Yes** | Bulk Approve/Reject *(approvers)*, Bulk Export Excel/PDF | Mixed statuses clearly skip ineligible rows |
| `DO` / `Invoice` List | **Yes** | Bulk Print PDF (merged/ZIP), Bulk Export Excel | Read-only batch; no blind bulk-confirm of `DO` |
| `Products` / `Customers` / `Suppliers` | **Yes** | Bulk Activate / Deactivate, Bulk Export Excel | Confirm dialog shows affected count |
| `Leave Requests` | **Yes** | Bulk Approve, Bulk Reject *(reason required)* | HR / Director only |
| `Stock Ledger` / `Journal Entries` / `Audit Logs` | **Export only** (or no checkbox) | Export filtered range to Excel | Immutable logs — never bulk-delete or bulk-edit |

---

## 5. Layout Integrity, Symmetry & Anti-Overflow Rules

Every screen MUST look aligned and stable at **`1024×768`**, **`1280×720`**, **`1440×900`**, and **`1920×1080`**.

1. **Zero Page-Level Horizontal Scroll:**
   - App shell uses `overflow-x-hidden` on outer layout wrapper.
   - Every flex/grid child holding text or tables MUST include `min-w-0`.
   - Wide tables scroll **inside their own table wrapper (`overflow-x-auto`)** only.
2. **Symmetric Spacing Grid:**
   - Strict `4px` / `8px` spacing scale (`gap-2`, `gap-3`, `gap-4`, `p-4`, `p-5`).
   - Page header, filter bar, bulk bar, table container, and pagination footer share the exact same left/right alignment edges.
3. **Table Column Discipline:**
   - Explicit `minWidth` on all columns — never let narrow screens crush text into 1-word-per-line vertical strips!
   - Pin left key column (Checkbox + Document No.) and pin right `Actions` column on wide tables.
   - Long text columns (product name, customer name, notes) use single-line `truncate` + hover tooltip.
   - Numeric/money columns are always `text-right` + `whitespace-nowrap` + `tabular-nums`.
   - Status and Date columns use `whitespace-nowrap`.
4. **Balanced Form & Detail Grids:**
   - Document header metadata uses consistent 2-col (`1024px`) / 3-col (`>=1280px`) CSS grid with equal-height inputs (`34px–36px`) and aligned top labels.
   - KPI summary rows use balanced grids (`grid-cols-2 lg:grid-cols-4`, equal height, no orphan half-empty row).
   - Totals panel on document pages stays cleanly right-aligned (`w-full md:w-[340px] ml-auto`) with aligned label/value rows.
5. **All 4 UI States Handled on Every View:**
   - **Loading:** Table/page skeleton matching final row height (prevents layout jump / CLS).
   - **Empty:** Crisp minimal empty message + primary action button (never blank white space).
   - **Error:** Inline alert strip with error code, message, `traceId`, and `Retry` button.
   - **Forbidden (`403`):** Clean access-denied panel listing required permission.

---

## 6. Standard Page Templates

### 6.1 List Page (`<Module>ListPage`)
1. Header row: Page title + concise count + primary button (`+ New PO`).
2. Filter bar: Search input, Status select, Date range, Warehouse/Partner select, Reset button (wraps cleanly into 2 neat rows at `1024px`, never overlaps).
3. Conditional `<BulkActionBar>` (slides cleanly above table when rows checked).
4. Data table (sticky header, hairline row dividers, row height `38px`, pinned Doc No. & Actions).
5. Compact pagination footer (`Showing 1–20 of 148`, page size selector `20 / 50 / 100`).

### 6.2 Document Form / Detail Page (`<Document>FormPage`)
1. **Sticky Header Bar:** Doc No. + `<StatusIndicator>` + compact linear progress steps + permission- & state-aware Action Buttons (every critical button wired to `<ConfirmActionDialog>`).
2. **Metadata Grid:** Partner, Warehouse, Dates, Payment Terms, Reference, Notes.
3. **Line Items Table:** Inline editable when `DRAFT`/`REJECTED`, strictly read-only otherwise. Product picker auto-fills UoM, price, tax, and available stock indicator. Right-aligned live totals.
4. **Bottom Tabs:** `Linked Documents` (PO ↔ GRN ↔ Bill; SO ↔ DO ↔ Invoice) | `Journal Entry` (balanced DR/CR lines) | `Audit History` (timeline).

---

## 7. State Management & Auth Flow
- **TanStack Query v5:** Server state, caching, automatic invalidation after mutations (e.g., confirming a `DO` invalidates `stockBalances`, `stockLedger`, `salesOrder`, `journalEntries`, and `dashboard`).
- **Zustand (`authStore`):** Holds `accessToken`, `user`, `permissions: Set<string>`.
- **Axios Interceptor (`api/http.ts`):**
  - Attaches `Authorization: Bearer <token>`.
  - On `401`, queues in-flight requests, calls `POST /auth/refresh` once, updates token, and retries queued requests. Redirects to `/login` if refresh fails.
  - Sends `Idempotency-Key` header on posting/payment/confirm mutations.
- **`<PermissionGate permission="...">`:** Hides or disables unauthorized UI controls (backend always re-enforces).
