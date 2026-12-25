# Design — Real-Time Notification Center (SSE) & SLA Reminders (`#109`)

- **Issue:** `#109`
- **Module:** `reporting` (`modules/notifications`)
- **Migration:** `V24__init_notifications.sql`

## 1. Purpose
Push real-time in-app notifications via **Server-Sent Events (SSE)** (zero extra broker needed!) when documents are submitted, approved, rejected, or breach pending SLA hours (`> 24h`).

## 2. Schema (`V24__init_notifications.sql`)
- `notifications` (`id`, `recipient_user_id UUID`, `role_code VARCHAR(40)`, `severity VARCHAR(16)` [`INFO`, `WARNING`, `CRITICAL`], `title VARCHAR(180)`, `body TEXT`, `entity_type VARCHAR(40)`, `entity_id UUID`, `is_read BOOLEAN NOT NULL DEFAULT FALSE`, `read_at TIMESTAMPTZ`, `created_at TIMESTAMPTZ`)

## 3. API Endpoints
- `GET /api/v1/notifications?unreadOnly=false` (authenticated) — lists notifications addressed to current user or any of their roles.
- `GET /api/v1/notifications/stream` (`text/event-stream`, authenticated) — SSE stream pushing new notifications in real time via `SseEmitter` registry (heartbeat every 30s).
- `POST /api/v1/notifications/{id}/read` / `POST /api/v1/notifications/read-all` (authenticated).
- `POST /api/v1/notifications/scan-sla` (`reporting:dashboard:read` or `@Scheduled`) — detects pending PR/PO/SO/Adj/Leave older than 24h and creates SLA warning notifications idempotently.
