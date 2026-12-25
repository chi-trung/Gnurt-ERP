package com.gnurt.erp.modules.sales.domain;

import com.gnurt.erp.shared.domain.AuditableEntity;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * B2B customer-tier price list (V19__init_price_lists.sql, issue #103).
 */
@Entity
@Table(name = "price_lists")
public class PriceList extends AuditableEntity {

    @Column(name = "code", nullable = false, unique = true, length = 32)
    private String code;

    @Column(name = "name", nullable = false, length = 128)
    private String name;

    @Column(name = "tier", nullable = false, length = 24)
    private String tier;

    @Column(name = "currency", nullable = false, length = 8)
    private String currency = "VND";

    @Column(name = "effective_from", nullable = false)
    private LocalDate effectiveFrom;

    @Column(name = "effective_to")
    private LocalDate effectiveTo;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    @OneToMany(mappedBy = "priceList", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<PriceListRule> rules = new ArrayList<>();

    protected PriceList() {
        // JPA
    }

    public PriceList(String code, String name, String tier, String currency,
                     LocalDate effectiveFrom, LocalDate effectiveTo, boolean active) {
        this.code = code;
        this.name = name;
        this.tier = tier;
        this.currency = currency == null || currency.isBlank() ? "VND" : currency;
        this.effectiveFrom = effectiveFrom;
        this.effectiveTo = effectiveTo;
        this.active = active;
    }

    public String getCode() {
        return code;
    }

    public String getName() {
        return name;
    }

    public String getTier() {
        return tier;
    }

    public String getCurrency() {
        return currency;
    }

    public LocalDate getEffectiveFrom() {
        return effectiveFrom;
    }

    public LocalDate getEffectiveTo() {
        return effectiveTo;
    }

    public boolean isActive() {
        return active;
    }

    public long getVersion() {
        return version;
    }

    public List<PriceListRule> getRules() {
        return rules;
    }

    public void update(String code, String name, String tier, String currency,
                       LocalDate effectiveFrom, LocalDate effectiveTo, boolean active) {
        this.code = code;
        this.name = name;
        this.tier = tier;
        this.currency = currency == null || currency.isBlank() ? "VND" : currency;
        this.effectiveFrom = effectiveFrom;
        this.effectiveTo = effectiveTo;
        this.active = active;
    }

    public void replaceRules(List<PriceListRule> newRules) {
        rules.clear();
        for (PriceListRule rule : newRules) {
            rule.attachTo(this);
            rules.add(rule);
        }
    }
}
