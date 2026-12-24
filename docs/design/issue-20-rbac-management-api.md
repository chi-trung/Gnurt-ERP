# API Design — Issue #20: RBAC Users, Roles & Permissions Management

- **Issue:** #20
- **Implementation PR:** `features/Implementation_RbacUsersRolesApi` (cross-linked in PR body)
- **Spec Reference:** `docs/01-domain-overview.md#4-roles-overview` + `#5-rbac-permission-matrix`, `docs/04-api-conventions.md#3-rest-endpoint-catalog`

## 1. Authorisation Rules

| Endpoint group | Required authority |
| --- | --- |
| `/api/v1/identity/users/**` | `identity:user:manage` |
| `/api/v1/identity/roles/**` | `identity:role:manage` |
| `/api/v1/identity/permissions` | `identity:role:manage` |
| `/api/v1/identity/audit-logs` | `identity:audit:read` (issue #21) |

`@PreAuthorize` is enforced on every controller method; missing authority → `403 FORBIDDEN`
in the standard `ApiResponse` envelope. The frontend `PermissionGate` mirrors the same codes.

## 2. Seeded Data (idempotent, runs once per startup when `app.seed.enabled=true`)

**7 system roles (`is_system = true`):** `ADMIN`, `DIRECTOR`, `PURCHASING`, `WAREHOUSE`,
`SALES`, `ACCOUNTANT`, `HR`.

**Full permission matrix** — every code in `docs/01-domain-overview.md#5` (47 codes across
`identity`, `masterdata`, `purchasing`, `inventory`, `sales`, `accounting`, `hrm`, `reporting`)
with the exact role → permission grants from that table. `ADMIN` receives every permission.

**Demo accounts** (from `README.md`), all `status = ACTIVE` and mapped to branch `BR-HCM`
(Hanoi users could be moved later):

| Email | Password | Role |
| --- | --- | --- |
| `admin@gnurt-erp.local` | `Admin@123456` | `ADMIN` |
| `director@gnurt-erp.local` | `Erp@123456` | `DIRECTOR` |
| `purchasing@gnurt-erp.local` | `Erp@123456` | `PURCHASING` |
| `warehouse@gnurt-erp.local` | `Erp@123456` | `WAREHOUSE` |
| `sales@gnurt-erp.local` | `Erp@123456` | `SALES` |
| `accountant@gnurt-erp.local` | `Erp@123456` | `ACCOUNTANT` |
| `hr@gnurt-erp.local` | `Erp@123456` | `HR` |

Also seeded: branches `BR-HCM` (Ho Chi Minh City) and `BR-HN` (Hanoi).

Idempotency: each row is matched by natural key (`code`, `email`, permission code) and only
inserted when missing; existing passwords are never overwritten and role/permission links are
reconciled to the matrix so re-running the seeder converges to the same state.

## 3. Endpoints

### Users
| Method | Path | Body / Query | Response |
| --- | --- | --- | --- |
| `GET` | `/api/v1/identity/users` | `page`, `size`, `sort`, `search` (email/full name), `status`, `roleCode`, `branchId` | `PageResponse<UserResponse>` |
| `POST` | `/api/v1/identity/users` | `{ email, password, fullName, phone?, branchId?, departmentId?, roleCodes: [...] }` | `201` `UserResponse` |
| `PUT` | `/api/v1/identity/users/{id}` | `{ fullName, phone?, branchId?, departmentId?, roleCodes: [...] }` | `200` `UserResponse` |
| `PATCH` | `/api/v1/identity/users/{id}/status` | `{ status: "ACTIVE" \| "LOCKED" }` | `200` `UserResponse` |

`UserResponse`:
```json
{
  "id": "6f0e…",
  "email": "sales@gnurt-erp.local",
  "fullName": "Sales Executive",
  "phone": "0901…",
  "branchId": "…",
  "branchCode": "BR-HCM",
  "departmentId": null,
  "status": "ACTIVE",
  "lastLoginAt": "2026-12-24T09:00:00Z",
  "roles": ["SALES"],
  "permissions": ["masterdata:product:read", "sales:order:write", "…"],
  "createdAt": "…",
  "updatedAt": "…"
}
```
Rules:
- `email` is unique (case-insensitive) → duplicate returns `409 DUPLICATE_RESOURCE`.
- `password` must be ≥ 8 chars and validated by Jakarta Bean Validation (`@Size(min = 8)`);
  hashed with BCrypt, never returned in any response.
- Unknown role code in `roleCodes` → `400 VALIDATION_ERROR` with `details[].field = "roleCodes"`.
- **Locking a user (`status = LOCKED`) revokes all active refresh tokens immediately** so the
  account is signed out on every device. Unlocking does not restore them (`200`).
- Status change writes an immutable audit row (`USER_STATUS_CHANGE`, before/after JSON).
- `password_hash` is never exposed; there is no hard delete of users.

### Roles
| Method | Path | Body | Response |
| --- | --- | --- | --- |
| `GET` | `/api/v1/identity/roles` | — | `List<RoleResponse>` (code, name, description, isSystem, permissionCodes, userCount) |
| `POST` | `/api/v1/identity/roles` | `{ code, name, description?, permissionCodes? }` | `201` `RoleResponse` |
| `PUT` | `/api/v1/identity/roles/{id}` | `{ name, description? }` | `200` `RoleResponse` |
| `PUT` | `/api/v1/identity/roles/{id}/permissions` | `{ permissionCodes: [...] }` | `200` `RoleResponse` |

Rules:
- `code` is unique uppercase `^[A-Z][A-Z0-9_]*$`; system roles cannot be renamed or deleted.
- Unknown permission code → `400 VALIDATION_ERROR` (`details[].field = "permissionCodes"`).
- Replacing permissions writes an audit row (`ROLE_PERMISSIONS_UPDATE`).
- No delete of roles that are assigned to users (`409 DUPLICATE_RESOURCE`/conflict guard).

### Permissions
| Method | Path | Query | Response |
| --- | --- | --- | --- |
| `GET` | `/api/v1/identity/permissions` | `module?` | `List<PermissionResponse>` (code, module, description) |

## 4. Error Codes Used
`VALIDATION_ERROR (400)`, `UNAUTHORIZED (401)`, `FORBIDDEN (403)`, `RESOURCE_NOT_FOUND (404)`,
`DUPLICATE_RESOURCE (409)`.

## 5. Acceptance Tests (Implementation PR)
- Seeder is idempotent: running it twice keeps 7 roles, the exact permission matrix and 7 demo accounts.
- `admin` can list/create/update users and roles; `sales` calling `/identity/users` → `403 FORBIDDEN`.
- User with role lacking `sales:order:approve` calling an approve-protected endpoint → `403`.
- `PATCH /users/{id}/status` → `LOCKED` immediately invalidates existing refresh tokens (`401` on refresh).
