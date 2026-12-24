package com.gnurt.erp.modules.purchasing.domain;

/**
 * Supplier Bill state machine (docs/02-business-flows.md §2.7):
 * DRAFT → POSTED → PARTIALLY_PAID → PAID, or CANCELLED from DRAFT.
 */
public enum BillStatus {
    DRAFT,
    POSTED,
    PARTIALLY_PAID,
    PAID,
    CANCELLED;

    public boolean canEdit() {
        return this == DRAFT;
    }

    public boolean canPost() {
        return this == DRAFT;
    }

    public boolean canCancel() {
        return this == DRAFT;
    }
}
