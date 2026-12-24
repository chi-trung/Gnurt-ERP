package com.gnurt.erp.modules.masterdata.domain;

import com.gnurt.erp.shared.domain.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

@Entity
@Table(name = "uoms")
public class Uom extends AuditableEntity {

    @Column(name = "code", nullable = false, unique = true, length = 32)
    private String code;

    @Column(name = "name", nullable = false, length = 128)
    private String name;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    protected Uom() {
        // JPA
    }

    public Uom(String code, String name) {
        this.code = code;
        this.name = name;
        this.active = true;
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

    public void update(String name, Boolean active) {
        if (name != null) {
            this.name = name;
        }
        if (active != null) {
            this.active = active;
        }
    }
}
