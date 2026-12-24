package com.gnurt.erp.modules.sales.domain;

/** Sales Return workflow (docs/02-business-flows.md §1.2). */
public enum SalesReturnStatus {
    DRAFT,
    PENDING_APPROVAL,
    APPROVED,
    RECEIVED,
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

    public boolean canReceive() {
        return this == APPROVED;
    }

    public boolean canCancel() {
        return this == DRAFT || this == PENDING_APPROVAL;
    }
}
