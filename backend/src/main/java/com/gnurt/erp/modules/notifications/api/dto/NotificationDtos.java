package com.gnurt.erp.modules.notifications.api.dto;

import java.time.Instant;
import java.util.UUID;

/**
 * Notification payloads (issue #109, docs/design/issue-109-realtime-notifications-sse.md).
 */
public final class NotificationDtos {

    private NotificationDtos() {
    }

    public record NotificationDto(
            UUID id,
            String severity,
            String title,
            String body,
            String entityType,
            UUID entityId,
            boolean isRead,
            Instant readAt,
            Instant createdAt) {
    }

    public record SlaScanResponse(int created) {
    }
}
