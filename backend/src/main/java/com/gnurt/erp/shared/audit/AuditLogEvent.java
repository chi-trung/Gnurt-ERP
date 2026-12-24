package com.gnurt.erp.shared.audit;

import java.util.UUID;

/**
 * Cross-module audit event published through Spring's {@code ApplicationEventPublisher}.
 * Any module may publish without importing identity internals
 * (docs/00-architecture.md §3, docs/design/issue-21-audit-log-api.md).
 *
 * @param before optional snapshot of the entity before the change (sensitive keys are redacted)
 * @param after  optional snapshot of the entity after the change (sensitive keys are redacted)
 */
public record AuditLogEvent(
        UUID actorId,
        String actorEmail,
        String action,
        String entityType,
        UUID entityId,
        String entityNo,
        Object before,
        Object after,
        String ipAddress) {

    public static AuditLogEvent of(String action, String entityType, UUID entityId, String entityNo,
                                   Object before, Object after) {
        return new AuditLogEvent(null, null, action, entityType, entityId, entityNo, before, after, null);
    }

    public AuditLogEvent withActor(UUID newActorId, String newActorEmail) {
        return new AuditLogEvent(newActorId, newActorEmail, action, entityType, entityId, entityNo,
                before, after, ipAddress);
    }
}
