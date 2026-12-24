package com.gnurt.erp.modules.sales.domain;

/** Sales Invoice state machine (docs/02-business-flows.md §2.7). */
public enum SalesInvoiceStatus {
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
