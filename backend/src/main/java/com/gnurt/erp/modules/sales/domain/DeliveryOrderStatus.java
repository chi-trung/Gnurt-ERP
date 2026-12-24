package com.gnurt.erp.modules.sales.domain;

/** Delivery Order state machine (docs/02-business-flows.md §2.6): DRAFT → CONFIRMED | CANCELLED. */
public enum DeliveryOrderStatus {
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
