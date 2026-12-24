# UI Design — Issue #23: Master Data Management Screens

- **Issue:** #23
- **Company Context:** Gnurt Distribution Co., Ltd. (`CAT-LAP`, `CAT-MON`, `CAT-ACC`, `CAT-OFF`, `WH-HCM-01`, `WH-HCM-02`, `WH-HN-01`)
- **API Contract:** `docs/04-api-conventions.md` (`/masterdata/*`)
- **Ref:** `docs/05-frontend-spec.md#3-4`, `docs/01-domain-overview.md#3-4`

## 1. Screens & Bulk Action Rules
| Screen | Route | Checkboxes? | Allowed Bulk Actions | Guard |
| --- | --- | :---: | --- | --- |
| Products & SKUs | `/masterdata/products` | **Yes** | Bulk Activate, Bulk Deactivate, Export Excel | `<ConfirmActionDialog>` summarizes count; `standardCost` hidden when lacking `inventory:cost:read` (`SALES`). |
| Customers & Suppliers | `/masterdata/partners` | **Yes** | Bulk Activate, Bulk Deactivate, Export Excel | Tabs switch `CUSTOMERS` / `SUPPLIERS`; shows `creditLimit` & `paymentTermsDays` for customers. |
| Warehouses | `/masterdata/warehouses` | No | — | Read/manage branch-linked warehouses (`BR-HCM`, `BR-HN`). |
| Categories / UoMs / Taxes | `/masterdata/settings` | No | — | Clean 3-tab flat table view. |
| Chart of Accounts | `/masterdata/accounts` | No | — | Structured CoA list (`1010`..`5190`) showing account type, normal balance (`DEBIT`/`CREDIT`), and postable indicator. |

## 2. Layout & Anti-Slop Rules
- Flat hairline-bordered tables (`DataTable`), strictly internal horizontal scroll.
- `CurrencyText` right-aligned with `tabular-nums` for `standardCost`, `salePrice`, `creditLimit`.
- `StatusIndicator` dot+text (`Active` / `Inactive`).
- All 4 states (Skeleton / Empty / Error w/ `traceId` + Retry / Data) handled cleanly.
