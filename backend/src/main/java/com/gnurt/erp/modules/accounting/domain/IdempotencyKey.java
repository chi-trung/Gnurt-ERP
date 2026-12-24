package com.gnurt.erp.modules.accounting.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Stored response for an {@code Idempotency-Key} header (docs/04-api-conventions.md §2,
 * table {@code idempotency_keys} created in V2).
 */
@Entity
@Table(name = "idempotency_keys")
public class IdempotencyKey {

    @Id
    @Column(name = "key", nullable = false, length = 128)
    private String key;

    @Column(name = "user_id")
    private UUID userId;

    @Column(name = "endpoint")
    private String endpoint;

    @Column(name = "response_code")
    private Integer responseCode;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "response_body", columnDefinition = "jsonb")
    private Map<String, Object> responseBody;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "created_by")
    private UUID createdBy;

    @Column(name = "updated_by")
    private UUID updatedBy;

    protected IdempotencyKey() {
        // JPA
    }

    public IdempotencyKey(String key, UUID userId, String endpoint, Integer responseCode,
                          Map<String, Object> responseBody) {
        this.key = key;
        this.userId = userId;
        this.endpoint = endpoint;
        this.responseCode = responseCode;
        this.responseBody = responseBody;
    }

    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now();
        if (createdAt == null) {
            createdAt = now;
        }
        updatedAt = now;
    }

    public String getKey() {
        return key;
    }

    public Integer getResponseCode() {
        return responseCode;
    }

    public Map<String, Object> getResponseBody() {
        return responseBody;
    }
}
