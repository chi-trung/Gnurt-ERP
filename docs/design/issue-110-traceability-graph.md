# Design — End-to-End Document Traceability Graph (`#110`)

- **Issue:** `#110`
- **Module:** `reporting` (read-only cross-table SQL query — **no new migration required!**)

## 1. Purpose
Provide a visual clickable lineage graph tracing any business document upstream & downstream across the entire ERP:
- **P2P Chain:** `PR` → `PO` → `GRN` → `Supplier Bill` → `AP Payment` → `Journal Entry`
- **O2C Chain:** `QT` → `SO` → `DO` → `Sales Invoice` → `AR Receipt` → `Sales Return` → `Journal Entry`

## 2. API Endpoint
- `GET /api/v1/reporting/traceability?entityType={PR|PO|GRN|BILL|QT|SO|DO|INVOICE|RETURN}&entityId={uuid}` (`reporting:dashboard:read`)
- Response:
  ```json
  {
    "rootType": "PO",
    "rootId": "...",
    "nodes": [
      { "id": "...", "entityType": "PR", "docNo": "PR-2026-00001", "date": "2026-12-01", "status": "CONVERTED_TO_PO", "amount": 50000000, "route": "/purchasing/requisitions" }
    ],
    "edges": [
      { "fromId": "...", "toId": "...", "relation": "CONVERTED_TO" }
    ]
  }
  ```

## 3. UI Design
- Clean crisp horizontal lineage lane (`TraceabilityGraph.tsx`) rendered inside a `SlideOverDrawer` or dedicated tab on document detail pages:
  - Hairline-bordered document nodes grouped by stage (`01 → 06`).
  - Subtle connector arrows between upstream/downstream documents.
  - Current root document highlighted with sapphire border; dot+text status indicator; formatted VND amount; clicking any node jumps directly to that screen!
