package com.gnurt.erp.modules.purchasing.domain;

/**
 * Goods Receipt Note state machine (docs/02-business-flows.md §2.3):
 * {@code DRAFT → CONFIRMED | CANCELLED}. Confirmed GRNs are immutable.
 */
public enum GrnStatus {
    DRAFT,
    CONFIRMED,
    CANCELLED;

    public boolean canEdit() {
        return this == DRAFT;
    }

    public boolean canConfirm() {
        return this == DRAFT;
    }

    public boolean canCancel() {
        return this == DRAFT;
    }
}
