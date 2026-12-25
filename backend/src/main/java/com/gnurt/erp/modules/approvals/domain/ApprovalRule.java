package com.gnurt.erp.modules.approvals.domain;

import com.gnurt.erp.shared.domain.AuditableEntity;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/**
 * Configurable multi-level approval rule (V17__init_approval_rules.sql, issue #108).
 */
@Entity
@Table(name = "approval_rules")
public class ApprovalRule extends AuditableEntity {

    @Column(name = "code", nullable = false, unique = true, length = 64)
    private String code;

    @Column(name = "name", nullable = false, length = 160)
    private String name;

    @Column(name = "doc_type", nullable = false, length = 24)
    private String docType;

    @Column(name = "min_amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal minAmount = BigDecimal.ZERO;

    @Column(name = "max_amount", precision = 19, scale = 4)
    private BigDecimal maxAmount;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    @Column(name = "priority", nullable = false)
    private int priority = 10;

    @OneToMany(mappedBy = "rule", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @OrderBy("stepOrder ASC")
    private List<ApprovalRuleStep> steps = new ArrayList<>();

    protected ApprovalRule() {
        // JPA
    }

    public ApprovalRule(String code, String name, String docType, BigDecimal minAmount,
                        BigDecimal maxAmount, boolean active, int priority) {
        this.code = code;
        this.name = name;
        this.docType = docType;
        this.minAmount = scale(minAmount == null ? BigDecimal.ZERO : minAmount);
        this.maxAmount = maxAmount == null ? null : scale(maxAmount);
        this.active = active;
        this.priority = priority;
    }

    public String getCode() {
        return code;
    }

    public String getName() {
        return name;
    }

    public String getDocType() {
        return docType;
    }

    public BigDecimal getMinAmount() {
        return minAmount;
    }

    public BigDecimal getMaxAmount() {
        return maxAmount;
    }

    public boolean isActive() {
        return active;
    }

    public int getPriority() {
        return priority;
    }

    public List<ApprovalRuleStep> getSteps() {
        return steps;
    }

    public void update(String code, String name, String docType, BigDecimal minAmount,
                       BigDecimal maxAmount, boolean active, int priority) {
        this.code = code;
        this.name = name;
        this.docType = docType;
        this.minAmount = scale(minAmount == null ? BigDecimal.ZERO : minAmount);
        this.maxAmount = maxAmount == null ? null : scale(maxAmount);
        this.active = active;
        this.priority = priority;
    }

    public void replaceSteps(List<ApprovalRuleStep> newSteps) {
        steps.clear();
        for (ApprovalRuleStep step : newSteps) {
            step.attachTo(this);
            steps.add(step);
        }
    }

    private static BigDecimal scale(BigDecimal value) {
        return value.setScale(4, RoundingMode.HALF_UP);
    }
}
