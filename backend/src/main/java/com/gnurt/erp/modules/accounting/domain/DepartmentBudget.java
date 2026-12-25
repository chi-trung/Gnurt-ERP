package com.gnurt.erp.modules.accounting.domain;

import com.gnurt.erp.shared.domain.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.UUID;

/**
 * Departmental budget for one fiscal period and expense account
 * (V23__init_budgets.sql, issue #107).
 */
@Entity
@Table(name = "department_budgets")
public class DepartmentBudget extends AuditableEntity {

    @Column(name = "fiscal_period_id", nullable = false)
    private UUID fiscalPeriodId;

    @Column(name = "department_id", nullable = false)
    private UUID departmentId;

    @Column(name = "account_id", nullable = false)
    private UUID accountId;

    @Column(name = "budget_amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal budgetAmount = BigDecimal.ZERO;

    @Column(name = "warning_threshold_pct", nullable = false, precision = 7, scale = 4)
    private BigDecimal warningThresholdPct = new BigDecimal("90.0000");

    @Column(name = "notes")
    private String notes;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected DepartmentBudget() {
        // JPA
    }

    public DepartmentBudget(UUID fiscalPeriodId, UUID departmentId, UUID accountId,
                            BigDecimal budgetAmount, BigDecimal warningThresholdPct, String notes) {
        this.fiscalPeriodId = fiscalPeriodId;
        this.departmentId = departmentId;
        this.accountId = accountId;
        this.budgetAmount = scale(budgetAmount);
        this.warningThresholdPct = warningThresholdPct == null
                ? new BigDecimal("90.0000") : warningThresholdPct.setScale(4, RoundingMode.HALF_UP);
        this.notes = notes;
    }

    public UUID getFiscalPeriodId() {
        return fiscalPeriodId;
    }

    public UUID getDepartmentId() {
        return departmentId;
    }

    public UUID getAccountId() {
        return accountId;
    }

    public BigDecimal getBudgetAmount() {
        return budgetAmount;
    }

    public BigDecimal getWarningThresholdPct() {
        return warningThresholdPct;
    }

    public String getNotes() {
        return notes;
    }

    public long getVersion() {
        return version;
    }

    public void update(UUID fiscalPeriodId, UUID departmentId, UUID accountId, BigDecimal budgetAmount,
                       BigDecimal warningThresholdPct, String notes) {
        this.fiscalPeriodId = fiscalPeriodId;
        this.departmentId = departmentId;
        this.accountId = accountId;
        this.budgetAmount = scale(budgetAmount);
        this.warningThresholdPct = warningThresholdPct == null
                ? new BigDecimal("90.0000") : warningThresholdPct.setScale(4, RoundingMode.HALF_UP);
        this.notes = notes;
    }

    private static BigDecimal scale(BigDecimal value) {
        return (value == null ? BigDecimal.ZERO : value).setScale(4, RoundingMode.HALF_UP);
    }
}
