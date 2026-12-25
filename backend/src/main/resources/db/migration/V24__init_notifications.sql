-- V24: Real-Time Notification Center (SSE) & SLA Reminders - issue #109
-- docs/design/issue-109-realtime-notifications-sse.md

CREATE TABLE notifications (
    id                 UUID         PRIMARY KEY,
    recipient_user_id  UUID,
    role_code          VARCHAR(40),
    severity           VARCHAR(16)  NOT NULL DEFAULT 'INFO',
    title              VARCHAR(180) NOT NULL,
    body               TEXT,
    entity_type        VARCHAR(40),
    entity_id          UUID,
    is_read            BOOLEAN      NOT NULL DEFAULT FALSE,
    read_at            TIMESTAMPTZ,
    created_at         TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT ck_notifications_severity CHECK (severity IN ('INFO', 'WARNING', 'CRITICAL'))
);

CREATE INDEX idx_notifications_recipient ON notifications (recipient_user_id);
CREATE INDEX idx_notifications_role ON notifications (role_code);
CREATE INDEX idx_notifications_created ON notifications (created_at DESC);
CREATE INDEX idx_notifications_entity ON notifications (entity_type, entity_id);
