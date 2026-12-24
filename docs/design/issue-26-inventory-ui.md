# UI Design — Issue #26: Inventory Management Screens

- **Issue:** #26
- **API Contract:** `docs/04-api-conventions.md` (`/inventory/*`)
- **Business Flows:** `docs/02-business-flows.md#13`, `#23`
- **Ref:** `docs/05-frontend-spec.md#3-4`, `#6`

## 1. Screens & Rules
| Screen | Route | Checkboxes? | Key Rules |
| --- | --- | :---: | --- |
| Stock Balances | `/inventory/balances` | No | Shows `onHandQty`, `reservedQty`, `availableQty` (`on_hand - reserved`), `movingAvgCost` (hidden if lacking `inventory:cost:read`), and `Low Stock Only` filter. |
| Stock Ledger | `/inventory/ledger` | **No (immutable)** | Append-only audit log of movements (`IN`, `OUT`, `TRANSFER_IN`, `TRANSFER_OUT`, `ADJ_IN`, `ADJ_OUT`, `RETURN_IN`). Export Excel only. |
| Goods Receipts (GRN) | `/inventory/grns` | No | `Confirm` opens `ConfirmActionDialog` warning that stock increases, MAC recalculates, and `DR 1200 / CR 2020` JE posts irreversibly. |
| Stock Transfers | `/inventory/transfers` | No | Inter-warehouse transfer list (`WH-HCM-01`, `WH-HCM-02`, `WH-HN-01`) with `Complete` confirm dialog. |
| Stock Adjustments | `/inventory/adjustments` | No | Count variance list; `Approve` / `Reject` dialogs require non-empty reason and explain gain/loss GL impact. |

## 2. Layout & Anti-Slop Rules
- Internal table scroll only; right-aligned `tabular-nums` for quantities and MAC; `StatusIndicator` dot+text.
