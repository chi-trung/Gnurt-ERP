package com.gnurt.erp.modules.identity.api.dto;

import java.time.Instant;
import java.util.UUID;

/**
 * Read-only payload for /api/v1/identity/audit-logs (docs/design/issue-21-audit-log-api.md).
 */
public record AuditLogDtos() {

    public record AuditLogResponse(
            UUID id,
            UUID actorId,
            String actorEmail,
            String action,
            String entityType,
            UUID entityId,
            String entityNo,
            String beforeJson,
            String afterJson,
            String ipAddress,
            Instant createdAt) {
    }
}
