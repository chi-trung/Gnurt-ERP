# API Design — Issue #4: JWT Authentication with Refresh Rotation

- **Issue:** #4
- **Implementation PR:** `features/Implementation_IdentityAuthApi` (cross-linked in PR body)
- **Spec Reference:** `docs/03-database-erd.md#v1--identity--system-core`, `docs/04-api-conventions.md#2-authentication--security-flow`

## 1. Database (Flyway `V2__init_identity.sql`)

> `V1__init_shared_core.sql` already owns `document_sequences` (Phase 0), so the identity
> migration is `V2`.

| Table | Key columns / constraints |
| --- | --- |
| `branches` | `id`, `code UNIQUE` (`BR-HCM`, `BR-HN`), `name`, `address`, `phone`, `is_active`, audit cols |
| `departments` | `id`, `branch_id FK`, `code UNIQUE`, `name`, `manager_id`, `is_active`, audit cols |
| `users` | `id`, `email UNIQUE`, `password_hash`, `full_name`, `phone`, `branch_id FK`, `department_id FK`, `status (ACTIVE|LOCKED)`, `last_login_at`, audit cols |
| `roles` / `permissions` | `code UNIQUE`, `name`/`module`, `is_system`; permission code format `module:resource:action` |
| `user_roles` / `role_permissions` | composite PKs, `ON DELETE CASCADE` |
| `refresh_tokens` | `id`, `user_id FK`, `token_hash UNIQUE` (SHA-256 hex), `expires_at`, `revoked_at`, `created_at` |
| `audit_logs` | see issue #21 design doc |
| `idempotency_keys` | `key PK`, `user_id`, `endpoint`, `response_code`, `response_body JSONB`, `created_at` |

## 2. Token Model

| Token | Format | Lifetime | Storage |
| --- | --- | --- | --- |
| Access token | JWT HS256 signed, claims `sub` (userId), `email`, `branchId`, `roles`, `permissions`, `iss`, `iat`, `exp` | 30 minutes (`app.security.jwt.access-token-ttl`) | Client memory only |
| Refresh token | Opaque 32-byte random, URL-safe base64 | 14 days (`app.security.jwt.refresh-token-ttl`) | Hash (SHA-256) in `refresh_tokens`; raw value never stored or logged |

- Signing secret comes from `JWT_SECRET` (`app.security.jwt.secret`), never hardcoded in production.
- Refresh rotation: every successful `POST /auth/refresh` revokes the presented token (`revoked_at = now()`)
  and returns a brand-new pair. Presenting a revocable-but-already-revoked token is treated as
  token theft → all active refresh tokens for that user are revoked and `401 UNAUTHORIZED` is returned.

## 3. Endpoints

### `POST /api/v1/auth/login` — public
Request:
```json
{ "email": "admin@gnurt-erp.local", "password": "Admin@123456" }
```
Response `200`:
```json
{
  "success": true,
  "data": {
    "tokenType": "Bearer",
    "accessToken": "<jwt>",
    "expiresIn": 1800,
    "refreshToken": "<opaque>",
    "user": {
      "id": "6f0e...",
      "email": "admin@gnurt-erp.local",
      "fullName": "System Administrator",
      "branchId": "…",
      "status": "ACTIVE",
      "roles": ["ADMIN"],
      "permissions": ["identity:user:manage", "…"]
    }
  },
  "message": "OK",
  "timestamp": "…",
  "traceId": "8f3a1c2d"
}
```
Errors:
| HTTP | Code | When |
| --- | --- | --- |
| `400` | `VALIDATION_ERROR` | Email blank / not an email / password blank |
| `401` | `UNAUTHORIZED` | Unknown email or wrong password (same message — no user enumeration) |
| `403` | `FORBIDDEN` | Correct credentials but `users.status = LOCKED` |

### `POST /api/v1/auth/refresh` — public
Request: `{ "refreshToken": "<opaque>" }` → `200` with the same token payload as login (rotated pair).
Errors: `401 UNAUTHORIZED` when the token is unknown, expired, or already revoked.

### `POST /api/v1/auth/logout` — authenticated
Request: `{ "refreshToken": "<opaque>" }` (optional body — when omitted, ALL active refresh tokens
of the caller are revoked). Response `200` with `data: null`, `message: "Logged out"`.
Revoking an already-revoked/unknown token is idempotent (`200`).

### `GET /api/v1/auth/me` — authenticated
Response `200` returns the same `user` object as login, re-read from the database so role and
permission changes apply immediately. `401 UNAUTHORIZED` without a valid access token.

## 4. Security Wiring
- `spring-boot-starter-oauth2-resource-server`: `NimbusJwtDecoder` (HS256, shared secret) +
  `JwtAuthenticationConverter` mapping the `permissions` claim → `SimpleGrantedAuthority`
  so `@PreAuthorize("hasAuthority('identity:user:manage')")` works unchanged.
- Stateless sessions, CSRF disabled, CORS for localhost dev origins.
- 401/403 are rendered with the standard `ApiResponse` error envelope by
  `RestAuthenticationEntryPoint` / `RestAccessDeniedHandler`.
- Passwords hashed with BCrypt; passwords and tokens are never logged (masked in audit listener, issue #21).

## 5. Edge Cases
- Locked user's existing refresh tokens are revoked immediately when an admin locks the account (issue #20).
- Login updates `users.last_login_at`.
- Refresh token TTL/expiry is enforced via `expires_at` (`401 UNAUTHORIZED` when expired).
- `expiresIn` is seconds until access-token expiry.

## 6. Acceptance Tests (Implementation PR)
- `POST /auth/login` valid → `200` + tokens + profile; wrong password → `401`; LOCKED user → `403`.
- `POST /auth/refresh` rotates: old token → `401`, new token → `200`; reuse of rotated token revokes family.
- `POST /auth/logout` revokes the refresh token; subsequent refresh → `401`.
- `GET /auth/me` with access token → `200`; without token → `401` envelope.
