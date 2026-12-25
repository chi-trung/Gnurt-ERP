package com.gnurt.erp.modules.approvals.domain;

import com.gnurt.erp.shared.domain.AuditableEntity;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * One approval run for a document: carries the ordered steps and the current position
 * (V17__init_approval_rules.sql, issue #108).
 */
@Entity
@Table(name = "approval_instances")
public class ApprovalInstance extends AuditableEntity {

    @Column(name = "doc_type", nullable = false, length = 24)
    private String docType;

    @Column(name = "doc_id", nullable = false)
    private UUID docId;

    @Column(name = "doc_no", nullable = false, length = 64)
    private String docNo;

    @Column(name = "rule_id")
    private UUID ruleId;

    @Column(name = "current_step", nullable = false)
    private int currentStep = 1;

    @Column(name = "total_steps", nullable = false)
    private int totalSteps = 1;

    @Column(name = "status", nullable = false, length = 16)
    private String status = "PENDING";

    @OneToMany(mappedBy = "instance", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @OrderBy("stepOrder ASC")
    private List<ApprovalInstanceStep> steps = new ArrayList<>();

    protected ApprovalInstance() {
        // JPA
    }

    public ApprovalInstance(String docType, UUID docId, String docNo, UUID ruleId, int totalSteps) {
        this.docType = docType;
        this.docId = docId;
        this.docNo = docNo;
        this.ruleId = ruleId;
        this.totalSteps = Math.max(1, totalSteps);
        this.currentStep = 1;
        this.status = "PENDING";
    }

    public String getDocType() {
        return docType;
    }

    public UUID getDocId() {
        return docId;
    }

    public String getDocNo() {
        return docNo;
    }

    public UUID getRuleId() {
        return ruleId;
    }

    public int getCurrentStep() {
        return currentStep;
    }

    public int getTotalSteps() {
        return totalSteps;
    }

    public String getStatus() {
        return status;
    }

    public List<ApprovalInstanceStep> getSteps() {
        return steps;
    }

    public void addStep(ApprovalInstanceStep step, boolean first) {
        step.attachTo(this);
        step.setStatus(first ? "PENDING" : "WAITING");
        steps.add(step);
    }

    public void advanceAfterApprove() {
        if (currentStep < totalSteps) {
            currentStep++;
            for (ApprovalInstanceStep step : steps) {
                if (step.getStepOrder() == currentStep) {
                    step.setStatus("PENDING");
                }
            }
        } else {
            this.status = "APPROVED";
        }
    }

    public void reject() {
        this.status = "REJECTED";
    }
}
