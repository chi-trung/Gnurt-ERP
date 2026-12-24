package com.gnurt.erp.modules.masterdata.domain;

import com.gnurt.erp.shared.domain.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.util.UUID;

/**
 * Warehouse belonging to a branch. The branch itself is owned by the identity module and
 * referenced by id only (cross-module boundary, AGENTS.md §1).
 */
@Entity
@Table(name = "warehouses")
public class Warehouse extends AuditableEntity {

    @Column(name = "branch_id", nullable = false)
    private UUID branchId;

    @Column(name = "code", nullable = false, unique = true, length = 32)
    private String code;

    @Column(name = "name", nullable = false, length = 128)
    private String name;

    @Column(name = "address")
    private String address;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    protected Warehouse() {
        // JPA
    }

    public Warehouse(UUID branchId, String code, String name, String address) {
        this.branchId = branchId;
        this.code = code;
        this.name = name;
        this.address = address;
        this.active = true;
    }

    public UUID getBranchId() {
        return branchId;
    }

    public String getCode() {
        return code;
    }

    public String getName() {
        return name;
    }

    public String getAddress() {
        return address;
    }

    public boolean isActive() {
        return active;
    }

    public void update(UUID branchId, String name, String address, Boolean active) {
        if (branchId != null) {
            this.branchId = branchId;
        }
        if (name != null) {
            this.name = name;
        }
        if (address != null) {
            this.address = address;
        }
        if (active != null) {
            this.active = active;
        }
    }
}
