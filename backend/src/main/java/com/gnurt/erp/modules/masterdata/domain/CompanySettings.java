package com.gnurt.erp.modules.masterdata.domain;

import com.gnurt.erp.shared.domain.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/**
 * Singleton company profile (docs/03-database-erd.md V2 — company_settings).
 */
@Entity
@Table(name = "company_settings")
public class CompanySettings extends AuditableEntity {

    @Column(name = "company_name", nullable = false)
    private String companyName;

    @Column(name = "tax_code", length = 64)
    private String taxCode;

    @Column(name = "base_currency", nullable = false, length = 8)
    private String baseCurrency = "VND";

    @Column(name = "address")
    private String address;

    @Column(name = "email")
    private String email;

    @Column(name = "phone", length = 64)
    private String phone;

    @Column(name = "logo_url", length = 512)
    private String logoUrl;

    @Column(name = "three_way_price_tolerance_pct", nullable = false, precision = 7, scale = 4)
    private java.math.BigDecimal threeWayPriceTolerancePct = new java.math.BigDecimal("2.0000");

    protected CompanySettings() {
        // JPA
    }

    public CompanySettings(String companyName, String baseCurrency) {
        this.companyName = companyName;
        this.baseCurrency = baseCurrency;
    }

    public String getCompanyName() {
        return companyName;
    }

    public String getTaxCode() {
        return taxCode;
    }

    public String getBaseCurrency() {
        return baseCurrency;
    }

    public String getAddress() {
        return address;
    }

    public String getEmail() {
        return email;
    }

    public String getPhone() {
        return phone;
    }

    public String getLogoUrl() {
        return logoUrl;
    }

    public java.math.BigDecimal getThreeWayPriceTolerancePct() {
        return threeWayPriceTolerancePct;
    }

    public void setThreeWayPriceTolerancePct(java.math.BigDecimal threeWayPriceTolerancePct) {
        this.threeWayPriceTolerancePct = threeWayPriceTolerancePct;
    }

    /** Partial update: null fields are left untouched. */
    public void update(String companyName, String taxCode, String baseCurrency, String address,
                       String email, String phone, String logoUrl) {
        if (companyName != null) {
            this.companyName = companyName;
        }
        if (taxCode != null) {
            this.taxCode = taxCode;
        }
        if (baseCurrency != null) {
            this.baseCurrency = baseCurrency;
        }
        if (address != null) {
            this.address = address;
        }
        if (email != null) {
            this.email = email;
        }
        if (phone != null) {
            this.phone = phone;
        }
        if (logoUrl != null) {
            this.logoUrl = logoUrl;
        }
    }
}
