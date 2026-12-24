package com.gnurt.erp.modules.masterdata.domain;

import com.gnurt.erp.shared.domain.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.math.BigDecimal;

@Entity
@Table(name = "taxes")
public class Tax extends AuditableEntity {

    @Column(name = "code", nullable = false, unique = true, length = 32)
    private String code;

    @Column(name = "name", nullable = false, length = 128)
    private String name;

    /** Percentage rate, e.g. 10.0000 = 10% (NUMERIC(7,4), docs/03-database-erd.md). */
    @Column(name = "rate", nullable = false, precision = 7, scale = 4)
    private BigDecimal rate = BigDecimal.ZERO;

    @Column(name = "is_default", nullable = false)
    private boolean defaultTax = false;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    protected Tax() {
        // JPA
    }

    public Tax(String code, String name, BigDecimal rate, boolean defaultTax) {
        this.code = code;
        this.name = name;
        this.rate = rate == null ? BigDecimal.ZERO : rate;
        this.defaultTax = defaultTax;
        this.active = true;
    }

    public String getCode() {
        return code;
    }

    public String getName() {
        return name;
    }

    public BigDecimal getRate() {
        return rate;
    }

    public boolean isDefaultTax() {
        return defaultTax;
    }

    public boolean isActive() {
        return active;
    }

    public void update(String name, BigDecimal rate, Boolean defaultTax, Boolean active) {
        if (name != null) {
            this.name = name;
        }
        if (rate != null) {
            this.rate = rate;
        }
        if (defaultTax != null) {
            this.defaultTax = defaultTax;
        }
        if (active != null) {
            this.active = active;
        }
    }
}
