package com.gnurt.erp.modules.purchasing.domain;

/**
 * Purchase Requisition state machine (docs/02-business-flows.md §2.1):
 * DRAFT → PENDING_APPROVAL → APPROVED → CONVERTED_TO_PO, or REJECTED / CANCELLED.
 */
public enum PrStatus {
    DRAFT,
    PENDING_APPROVAL,
    APPROVED,
    REJECTED,
    CONVERTED_TO_PO,
    CANCELLED;

    public boolean canEdit() {
        return this == DRAFT || this == REJECTED;
    }

    public boolean canSubmit() {
        return this == DRAFT || this == REJECTED;
    }

    public boolean canApprove() {
        return this == PENDING_APPROVAL;
    }

    public boolean canConvert() {
        return this == APPROVED;
    }

    public boolean canCancel() {
        return this == DRAFT || this == PENDING_APPROVAL;
    }
}
