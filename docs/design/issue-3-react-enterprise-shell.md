# UI Design — Issue #3: React Enterprise Shell & Design Tokens

- **Issue:** #3
- **Implementation PR:** #38 (`features/Implementation_ReactEnterpriseShell`)
- **Company Context:** Gnurt Distribution Co., Ltd. (IT & Office Equipment B2B)

## 1. Visual Direction (Anti-AI-Slop Enterprise)
- Tight radii: `3px` controls (`rounded-[3px]`), `4px` panels, `6px` dialogs.
- Flat surfaces with `1px solid #e4e4e7` hairline borders; no heavy drop shadows or neon gradients.
- Color ratio `90 / 8 / 2`: neutral canvas `#f6f7f9`, white surface `#ffffff`, single brand accent Deep Slate Navy `#1e3a5f`, semantic colors reserved strictly for status dots and alerts.
- Typography: `IBM Plex Sans` (`13px` body, `20px` page title) + `IBM Plex Mono` for codes/SKUs + `tabular-nums` for numbers.

## 2. Layout Shell (`MainErpLayout`)
- **Left Sidebar:** `240px` expanded / `56px` collapsed, grouped by domain (`Overview`, `Purchasing`, `Sales`, `Inventory`, `Accounting`, `HRM`, `Master Data`, `Administration`), RBAC-filtered.
- **Top Header Bar:** `48px` height, hairline bottom border, breadcrumb, quick search trigger (`Ctrl K`), active branch indicator (`BR-HCM`), user profile & sign-out.
- **Overflow Contract:** Outer wrapper `overflow-x-hidden`; workspace `<main>` and flex children enforce `min-w-0` so zero page-level horizontal scroll occurs at `1024px`, `1280px`, `1440px`, and `1920px`.

## 3. HTTP & Auth Contract
- Base URL: `/api/v1` (matching `docs/04-api-conventions.md`).
- Axios interceptor attaches `Authorization: Bearer <token>`, queues concurrent requests on `401` during single refresh rotation, and attaches `Idempotency-Key` on state-changing POST endpoints (`confirm`, `post`, `pay`, `approve`, `reject`, `cancel`, `reverse`, `close`).
- Auth state stored in Zustand (`authStore`); server state in TanStack Query v5.
