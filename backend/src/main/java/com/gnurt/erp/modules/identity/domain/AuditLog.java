package com.gnurt.erp.modules.identity.domain;

import com.gnurt.erp.shared.domain.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.Map;
import java.util.UUID;

/**
 * Append-only audit row. There is intentionally no setter/update path: rows are written once
 * and only read afterwards (docs/00-architecture.md §6).
 */
@Entity
@Table(name = "audit_logs")
public class AuditLog extends AuditableEntity {

    @Column(name = "actor_id")
    private UUID actorId;

    @Column(name = "actor_email")
    private String actorEmail;

    @Column(name = "action", nullable = false, length = 64)
    private String action;

    @Column(name = "entity_type", nullable = false, length = 64)
    private String entityType;

    @Column(name = "entity_id")
    private UUID entityId;

    @Column(name = "entity_no", length = 64)
    private String entityNo;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "before_json", columnDefinition = "jsonb")
    private Map<String, Object> beforeJson;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "after_json", columnDefinition = "jsonb")
    private Map<String, Object> afterJson;

    @Column(name = "ip_address", length = 64)
    private String ipAddress;

    protected AuditLog() {
        // JPA
    }

    public AuditLog(String action, String entityType, UUID entityId, String entityNo) {
        this.action = action;
        this.entityType = entityType;
        this.entityId = entityId;
        this.entityNo = entityNo;
    }

    public UUID getActorId() {
        return actorId;
    }

    public String getActorEmail() {
        return actorEmail;
    }

    public String getAction() {
        return action;
    }

    public String getEntityType() {
        return entityType;
    }

    public UUID getEntityId() {
        return entityId;
    }

    public String getEntityNo() {
        return entityNo;
    }

    public Map<String, Object> getBeforeJson() {
        return beforeJson;
    }

    public Map<String, Object> getAfterJson() {
        return afterJson;
    }

    public String getIpAddress() {
        return ipAddress;
    }

    public void assignActor(UUID actorId, String actorEmail) {
        if (this.actorId == null) {
            this.actorId = actorId;
        }
        if (this.actorEmail == null) {
            this.actorEmail = actorEmail;
        }
    }

    public void assignSnapshots(Map<String, Object> before, Map<String, Object> after) {
        this.beforeJson = before;
        this.afterJson = after;
    }

    public void assignIpAddress(String ipAddress) {
        if (this.ipAddress == null) {
            this.ipAddress = ipAddress;
        }
    }
}
