# UI Design — Issue #19: Shared ERP Table & Safety Primitives

- **Issue:** #19
- **Implementation PR:** #39 (`features/Implementation_SharedUiPrimitives`)
- **Ref:** `docs/05-frontend-spec.md#1`, `#3`, `#4`, `#5`

## 1. Component Inventory
| Component | Responsibility | Anti-Slop / Safety Rules |
| --- | --- | --- |
| `StatusIndicator` | Document & record status display | `6px` square dot + plain dark text (tables) or flat `1px` bordered uppercase tag (headers). **No pastel pill badges.** |
| `CurrencyText` | Monetary formatting (`VND` / `USD`) | Centralized `Intl.NumberFormat`, `tabular-nums`, right-aligned, negative values highlighted in `#b91c1c`. |
| `PermissionGate` | Client-side RBAC guard | Conditionally renders controls; backend always re-enforces via `@PreAuthorize`. |
| `ConfirmActionDialog` | Mandatory safety dialog | Plain-language impact summary, optional/required reason (`min 5 chars`), optional `typedConfirmValue` (e.g. `2026-12` for Close Period), disabled submit while loading. |
| `BulkActionBar` | Contextual batch toolbar | Shows `{N} selected`, eligible/skipped breakdown, caps batch at `50` items, clear button. |
| `DataTable` | TanStack Table v8 wrapper | Strictly internal `overflow-x-auto`, sticky header, `38px` row height, `minWidth` columns, `truncate` + tooltip, all 4 states (Skeleton / Empty / Error w/ `traceId` + Retry / Data). |
| `Button` | Flat enterprise button (`cva`) | `3px` radius, `primary` Slate Navy, `secondary`, `ghost`, `danger`, `dangerOutline`, loading spinner. |

## 2. Interactive Verification Surface
- `PrimitivesPreviewPage` mounted temporarily at `/dashboard` during Phase 0 (replaced by live SQL KPIs in Issue #14).
