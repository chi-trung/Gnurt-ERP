package com.gnurt.erp.modules.sales.domain;

/**
 * Sales Order state machine (docs/02-business-flows.md §2.5):
 * DRAFT → PENDING_APPROVAL → APPROVED (reserves stock) → PARTIALLY_DELIVERED → DELIVERED → CLOSED,
 * with REJECTED / CANCELLED.
 */
public enum SalesOrderStatus {
    DRAFT,
    PENDING_APPROVAL,
    APPROVED,
    REJECTED,
    PARTIALLY_DELIVERED,
    DELIVERED,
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

    public boolean canCancel() {
        return this == DRAFT || this == PENDING_APPROVAL || this == APPROVED;
    }
}
