package com.gnurt.erp.modules.purchasing.domain;

/**
 * Purchase Order state machine (docs/02-business-flows.md §2.2):
 * DRAFT → PENDING_APPROVAL → APPROVED → PARTIALLY_RECEIVED → RECEIVED → CLOSED,
 * or REJECTED / CANCELLED.
 */
public enum PoStatus {
    DRAFT,
    PENDING_APPROVAL,
    APPROVED,
    REJECTED,
    PARTIALLY_RECEIVED,
    RECEIVED,
    CLOSED,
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

    public boolean canReceive() {
        return this == APPROVED || this == PARTIALLY_RECEIVED;
    }

    public boolean canCancel() {
        return this == DRAFT || this == PENDING_APPROVAL || this == APPROVED;
    }
}
