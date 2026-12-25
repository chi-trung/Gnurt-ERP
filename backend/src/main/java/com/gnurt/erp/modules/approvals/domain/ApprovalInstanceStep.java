package com.gnurt.erp.modules.approvals.domain;

import com.gnurt.erp.shared.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "approval_instance_steps")
public class ApprovalInstanceStep extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "instance_id", nullable = false)
    private ApprovalInstance instance;

    @Column(name = "step_order", nullable = false)
    private int stepOrder;

    @Column(name = "required_role_code", nullable = false, length = 40)
    private String requiredRoleCode;

    @Column(name = "step_label", length = 120)
    private String stepLabel;

    @Column(name = "status", nullable = false, length = 16)
    private String status = "WAITING";

    @Column(name = "acted_by")
    private UUID actedBy;

    @Column(name = "acted_at")
    private Instant actedAt;

    @Column(name = "reason")
    private String reason;

    protected ApprovalInstanceStep() {
        // JPA
    }

    public ApprovalInstanceStep(int stepOrder, String requiredRoleCode, String stepLabel) {
        this.stepOrder = stepOrder;
        this.requiredRoleCode = requiredRoleCode;
        this.stepLabel = stepLabel;
    }

    void attachTo(ApprovalInstance instance) {
        this.instance = instance;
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

    public String getStatus() {
        return status;
    }

    public UUID getActedBy() {
        return actedBy;
    }

    public Instant getActedAt() {
        return actedAt;
    }

    public String getReason() {
        return reason;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public void recordAction(String status, UUID actorId, String reason) {
        this.status = status;
        this.actedBy = actorId;
        this.actedAt = Instant.now();
        this.reason = reason;
    }
}
