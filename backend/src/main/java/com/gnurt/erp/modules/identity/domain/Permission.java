package com.gnurt.erp.modules.identity.domain;

import com.gnurt.erp.shared.domain.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/**
 * Granular RBAC permission in the form {@code module:resource:action}
 * (docs/01-domain-overview.md §5).
 */
@Entity
@Table(name = "permissions")
public class Permission extends AuditableEntity {

    @Column(name = "code", nullable = false, unique = true, length = 64)
    private String code;

    @Column(name = "module", nullable = false, length = 32)
    private String module;

    @Column(name = "description")
    private String description;

    protected Permission() {
        // JPA
    }

    public Permission(String code, String module, String description) {
        this.code = code;
        this.module = module;
        this.description = description;
    }

    public String getCode() {
        return code;
    }

    public String getModule() {
        return module;
    }

    public String getDescription() {
        return description;
    }

    public void updateDescription(String description) {
        this.description = description;
    }
}
