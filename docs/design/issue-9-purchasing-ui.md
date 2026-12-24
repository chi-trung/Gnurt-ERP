# UI Design — Issue #9: Purchasing (P2P) Document Screens

- **Issue:** #9
- **API Contract:** `docs/04-api-conventions.md` (`/purchasing/*`)
- **Business Flows:** `docs/02-business-flows.md#11`, `#21-23`
- **Ref:** `docs/05-frontend-spec.md#3`, `#4`, `#6`

## 1. Screens & Bulk Actions
| Screen | Route | Checkboxes? | Allowed Bulk Actions | Safety Rules |
| --- | --- | :---: | --- | --- |
| Purchase Requisitions | `/purchasing/requisitions` | **Yes** | Bulk Approve, Bulk Reject *(reason required)*, Export | Only `PENDING_APPROVAL` rows eligible. |
| Purchase Orders | `/purchasing/orders` | **Yes** | Bulk Approve, Bulk Reject *(reason required)*, Export | Shows eligible vs skipped counts inside `BulkActionBar`. |
| Purchase Order Form | `/purchasing/orders/new`, `/purchasing/orders/:id` | Line items | — | Sticky action bar + `DocumentStepper`, inline line-item totals (`tabular-nums`), unsaved-changes guard, `ConfirmActionDialog` for Submit/Approve/Reject(+reason)/Cancel(+reason), tabs for Linked Docs / JE / Audit. |
| Supplier Bills | `/purchasing/bills` | No | — | `Post` opens `ConfirmActionDialog` warning that balanced `DR 2020 + DR 1310 / CR 2010` JE becomes immutable. |

## 2. Shared Component Added
- `DocumentStepper` (`src/components/erp/DocumentStepper.tsx`) — crisp flat linear workflow progress strip reusable across `PR`, `PO`, `SO`, `DO`, `Bill`, and `Invoice`.
