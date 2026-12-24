package com.gnurt.erp.modules.masterdata.domain;

import com.gnurt.erp.shared.domain.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.util.UUID;

@Entity
@Table(name = "categories")
public class Category extends AuditableEntity {

    @Column(name = "parent_id")
    private UUID parentId;

    @Column(name = "code", nullable = false, unique = true, length = 32)
    private String code;

    @Column(name = "name", nullable = false, length = 128)
    private String name;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    protected Category() {
        // JPA
    }

    public Category(UUID parentId, String code, String name) {
        this.parentId = parentId;
        this.code = code;
        this.name = name;
        this.active = true;
    }

    public UUID getParentId() {
        return parentId;
    }

    public String getCode() {
        return code;
    }

    public String getName() {
        return name;
    }

    public boolean isActive() {
        return active;
    }

    public void update(UUID parentId, String name, Boolean active) {
        if (parentId != null) {
            this.parentId = parentId;
        }
        if (name != null) {
            this.name = name;
        }
        if (active != null) {
            this.active = active;
        }
    }
}
