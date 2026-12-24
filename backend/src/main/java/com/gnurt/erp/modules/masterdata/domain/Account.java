package com.gnurt.erp.modules.masterdata.domain;

import com.gnurt.erp.shared.domain.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import java.util.UUID;

/**
 * Chart of Accounts entry (docs/01-domain-overview.md §3).
 */
@Entity
@Table(name = "accounts")
public class Account extends AuditableEntity {

    @Column(name = "code", nullable = false, unique = true, length = 32)
    private String code;

    @Column(name = "name", nullable = false, length = 128)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "account_type", nullable = false, length = 16)
    private AccountType accountType;

    @Enumerated(EnumType.STRING)
    @Column(name = "normal_balance", nullable = false, length = 8)
    private NormalBalance normalBalance;

    @Column(name = "parent_id")
    private UUID parentId;

    @Column(name = "is_postable", nullable = false)
    private boolean postable = true;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    protected Account() {
        // JPA
    }

    public Account(String code, String name, AccountType accountType, NormalBalance normalBalance,
                   UUID parentId, boolean postable) {
        this.code = code;
        this.name = name;
        this.accountType = accountType;
        this.normalBalance = normalBalance;
        this.parentId = parentId;
        this.postable = postable;
        this.active = true;
    }

    public String getCode() {
        return code;
    }

    public String getName() {
        return name;
    }

    public AccountType getAccountType() {
        return accountType;
    }

    public NormalBalance getNormalBalance() {
        return normalBalance;
    }

    public UUID getParentId() {
        return parentId;
    }

    public boolean isPostable() {
        return postable;
    }

    public boolean isActive() {
        return active;
    }

    public void update(String name, AccountType accountType, NormalBalance normalBalance,
                       UUID parentId, Boolean postable, Boolean active) {
        if (name != null) {
            this.name = name;
        }
        if (accountType != null) {
            this.accountType = accountType;
        }
        if (normalBalance != null) {
            this.normalBalance = normalBalance;
        }
        if (parentId != null) {
            this.parentId = parentId;
        }
        if (postable != null) {
            this.postable = postable;
        }
        if (active != null) {
            this.active = active;
        }
    }
}
