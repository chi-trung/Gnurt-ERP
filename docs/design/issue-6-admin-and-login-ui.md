# UI Design — Issue #6: Corporate Sign-In & Administration Console

- **Issue:** #6
- **Implementation PR:** #40 (`features/Implementation_AdminAndLoginUi`)
- **API Contract:** `docs/04-api-conventions.md` (`/auth/*`, `/identity/*`)

## 1. Screens Covered
1. **`/login` (`LoginPage`):**
   - Minimal flat corporate Sign In form inside an internal portal frame (`48px` top rule + centered `380px` hairline-bordered card).
   - **No** marketing hero text-left/card-right layout, **no** gradients or glow.
   - Password visibility toggle, inline validation & API error banner.
2. **`/admin/users` (`UsersPage`):**
   - Server-paginated `DataTable` with search & status filter.
   - Lock/Unlock action opens `ConfirmActionDialog`: locking **requires a non-empty reason** and revokes active refresh tokens immediately.
3. **`/admin/roles` (`RolesPage`):**
   - Split 2-column layout (`260px` Role selector + grouped Permission matrix checkboxes by module).
   - Dirty-state tracking enables `Save Permissions` only when changes exist; saving opens `ConfirmActionDialog`.
4. **`/admin/audit-logs` (`AuditLogsPage`):**
   - Immutable read-only table (**no edit/delete buttons or checkboxes**; Export Excel only).
   - Filters by `entityType`, `fromDate`, `toDate`.
   - Slide-over drawer displays `beforeJson` and `afterJson` in monospace blocks.

## 2. RBAC Guards
- `identity:user:manage` controls New User / Lock / Unlock.
- `identity:role:manage` controls Save Permissions.
- `identity:audit:read` controls Audit Logs access.
