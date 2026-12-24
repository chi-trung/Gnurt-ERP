package com.gnurt.erp.modules.identity.domain;

import com.gnurt.erp.shared.domain.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.util.UUID;

@Entity
@Table(name = "departments")
public class Department extends AuditableEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "branch_id", nullable = false)
    private Branch branch;

    @Column(name = "code", nullable = false, length = 32)
    private String code;

    @Column(name = "name", nullable = false, length = 128)
    private String name;

    @Column(name = "manager_id")
    private UUID managerId;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    protected Department() {
        // JPA
    }

    public Department(Branch branch, String code, String name) {
        this.branch = branch;
        this.code = code;
        this.name = name;
        this.active = true;
    }

    public Branch getBranch() {
        return branch;
    }

    public String getCode() {
        return code;
    }

    public String getName() {
        return name;
    }

    public UUID getManagerId() {
        return managerId;
    }

    public boolean isActive() {
        return active;
    }

    public void update(Branch branch, String name, UUID managerId, Boolean active) {
        if (branch != null) {
            this.branch = branch;
        }
        if (name != null) {
            this.name = name;
        }
        if (managerId != null) {
            this.managerId = managerId;
        }
        if (active != null) {
            this.active = active;
        }
    }
}
