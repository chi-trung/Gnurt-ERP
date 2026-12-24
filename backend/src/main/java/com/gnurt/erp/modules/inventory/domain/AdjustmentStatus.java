package com.gnurt.erp.modules.inventory.domain;

/**
 * Stock adjustment approval workflow:
 * {@code DRAFT → PENDING_APPROVAL → APPROVED | REJECTED}, with {@code CANCELLED} from
 * DRAFT / PENDING_APPROVAL (docs/02-business-flows.md §2.8, issue #24).
 */
public enum AdjustmentStatus {
    DRAFT,
    PENDING_APPROVAL,
    APPROVED,
    REJECTED,
    CANCELLED;

    public boolean canEdit() {
        return this == DRAFT;
    }

    public boolean canSubmit() {
        return this == DRAFT;
    }

    public boolean canApprove() {
        return this == PENDING_APPROVAL;
    }

    public boolean canReject() {
        return this == PENDING_APPROVAL;
    }

    public boolean canCancel() {
        return this == DRAFT || this == PENDING_APPROVAL;
    }
}
