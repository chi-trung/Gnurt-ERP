package com.gnurt.erp.modules.notifications.domain;

import com.gnurt.erp.shared.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * In-app notification addressed to a user or to a role
 * (V24__init_notifications.sql, issue #109).
 */
@Entity
@Table(name = "notifications")
public class Notification extends BaseEntity {

    @Column(name = "recipient_user_id")
    private UUID recipientUserId;

    @Column(name = "role_code", length = 40)
    private String roleCode;

    @Column(name = "severity", nullable = false, length = 16)
    private String severity = "INFO";

    @Column(name = "title", nullable = false, length = 180)
    private String title;

    @Column(name = "body")
    private String body;

    @Column(name = "entity_type", length = 40)
    private String entityType;

    @Column(name = "entity_id")
    private UUID entityId;

    @Column(name = "is_read", nullable = false)
    private boolean read;

    @Column(name = "read_at")
    private Instant readAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    protected Notification() {
        // JPA
    }

    public Notification(UUID recipientUserId, String roleCode, String severity, String title, String body,
                        String entityType, UUID entityId) {
        this.recipientUserId = recipientUserId;
        this.roleCode = roleCode;
        this.severity = severity == null ? "INFO" : severity;
        this.title = title;
        this.body = body;
        this.entityType = entityType;
        this.entityId = entityId;
        this.createdAt = Instant.now();
    }

    public UUID getRecipientUserId() {
        return recipientUserId;
    }

    public String getRoleCode() {
        return roleCode;
    }

    public String getSeverity() {
        return severity;
    }

    public String getTitle() {
        return title;
    }

    public String getBody() {
        return body;
    }

    public String getEntityType() {
        return entityType;
    }

    public UUID getEntityId() {
        return entityId;
    }

    public boolean isRead() {
        return read;
    }

    public Instant getReadAt() {
        return readAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void markRead() {
        if (!this.read) {
            this.read = true;
            this.readAt = Instant.now();
        }
    }
}
