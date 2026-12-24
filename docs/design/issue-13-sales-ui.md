# UI Design — Issue #13: Sales (O2C) Screens

- **Issue:** #13
- **API Contract:** `docs/04-api-conventions.md` (`/sales/*`, `/inventory/dos`)
- **Business Flows:** `docs/02-business-flows.md#12`, `#24-27`
- **Ref:** `docs/05-frontend-spec.md#3-4`, `#6`

## 1. Screens & Bulk / Safety Rules
| Screen | Route | Checkboxes? | Allowed Actions | Safety Rules |
| --- | --- | :---: | --- | --- |
| Quotations (`QT`) | `/sales/quotations` | No | Send, Accept, Convert to SO | Cost/margin fields never exposed to `SALES`. |
| Sales Orders (`SO`) | `/sales/orders` | **Yes** | Bulk Approve / Reject *(reason required)*, Export | Approve checks credit limit & reserves stock; Cancel releases reserved stock (if zero confirmed DOs). |
| Delivery Orders (`DO`) | `/sales/deliveries` | **Yes** | Bulk Print PDF / Export *(no blind bulk confirm!)* | Single `Confirm` warns stock decreases & posts `DR 5010 COGS / CR 1200 Inventory`. |
| Sales Invoices | `/sales/invoices` | **Yes** | Bulk Print PDF / Export | Single `Post` warns balanced `DR 1100 AR / CR 4010 + CR 2110` JE is immutable. |
| Sales Returns (`SRN`) | `/sales/returns` | No | Approve / Reject *(reason required)*, Receive | Receiving reverses stock at original DO cost & posts `DR 1200 / CR 5010`. |

## 2. Layout & Anti-Slop Rules
- Internal table horizontal scroll, pinned Doc No. & right-aligned `tabular-nums` money columns, `StatusIndicator` dot+text.
