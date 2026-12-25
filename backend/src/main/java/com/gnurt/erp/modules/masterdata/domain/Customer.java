package com.gnurt.erp.modules.masterdata.domain;

import com.gnurt.erp.shared.domain.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.math.BigDecimal;

/**
 * B2B customer with credit limit and payment terms (docs/03-database-erd.md V2 — customers).
 */
@Entity
@Table(name = "customers")
public class Customer extends AuditableEntity {

    @Column(name = "code", nullable = false, unique = true, length = 32)
    private String code;

    @Column(name = "name", nullable = false)
    private String name;

    @Column(name = "tax_code", length = 64)
    private String taxCode;

    @Column(name = "email")
    private String email;

    @Column(name = "phone", length = 32)
    private String phone;

    @Column(name = "address")
    private String address;

    @Column(name = "payment_terms_days", nullable = false)
    private int paymentTermsDays = 30;

    @Column(name = "credit_limit", nullable = false, precision = 19, scale = 4)
    private BigDecimal creditLimit = BigDecimal.ZERO;

    @Column(name = "price_tier", nullable = false, length = 24)
    private String priceTier = "RETAIL";

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected Customer() {
        // JPA
    }

    public Customer(String code, String name) {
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

    public String getTaxCode() {
        return taxCode;
    }

    public String getEmail() {
        return email;
    }

    public String getPhone() {
        return phone;
    }

    public String getAddress() {
        return address;
    }

    public int getPaymentTermsDays() {
        return paymentTermsDays;
    }

    public BigDecimal getCreditLimit() {
        return creditLimit;
    }

    public String getPriceTier() {
        return priceTier;
    }

    public boolean isActive() {
        return active;
    }

    public long getVersion() {
        return version;
    }

    public void update(String name, String taxCode, String email, String phone, String address,
                       Integer paymentTermsDays, BigDecimal creditLimit, Boolean active) {
        if (name != null) {
            this.name = name;
        }
        if (taxCode != null) {
            this.taxCode = taxCode;
        }
        if (email != null) {
            this.email = email;
        }
        if (phone != null) {
            this.phone = phone;
        }
        if (address != null) {
            this.address = address;
        }
        if (paymentTermsDays != null) {
            this.paymentTermsDays = paymentTermsDays;
        }
        if (creditLimit != null) {
            this.creditLimit = creditLimit;
        }
        if (active != null) {
            this.active = active;
        }
    }
}
