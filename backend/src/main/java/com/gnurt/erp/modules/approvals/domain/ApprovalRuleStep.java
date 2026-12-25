package com.gnurt.erp.modules.approvals.domain;

import com.gnurt.erp.shared.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "approval_rule_steps")
public class ApprovalRuleStep extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "rule_id", nullable = false)
    private ApprovalRule rule;

    @Column(name = "step_order", nullable = false)
    private int stepOrder;

    @Column(name = "required_role_code", nullable = false, length = 40)
    private String requiredRoleCode;

    @Column(name = "step_label", nullable = false, length = 120)
    private String stepLabel;

    protected ApprovalRuleStep() {
        // JPA
    }

    public ApprovalRuleStep(int stepOrder, String requiredRoleCode, String stepLabel) {
        this.stepOrder = stepOrder;
        this.requiredRoleCode = requiredRoleCode;
        this.stepLabel = stepLabel;
    }

    void attachTo(ApprovalRule rule) {
        this.rule = rule;
    }

    public int getStepOrder() {
        return stepOrder;
    }

    public String getRequiredRoleCode() {
        return requiredRoleCode;
    }

    public String getStepLabel() {
        return stepLabel;
    }
}
