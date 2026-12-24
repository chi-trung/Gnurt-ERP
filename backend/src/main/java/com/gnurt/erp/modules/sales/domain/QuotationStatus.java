package com.gnurt.erp.modules.sales.domain;

/**
 * Quotation state machine (docs/02-business-flows.md §2.4):
 * DRAFT → SENT → ACCEPTED → CONVERTED_TO_SO, with REJECTED / EXPIRED from SENT and
 * CANCELLED from DRAFT or SENT.
 */
public enum QuotationStatus {
    DRAFT,
    SENT,
    ACCEPTED,
    REJECTED,
    EXPIRED,
    CANCELLED,
    CONVERTED_TO_SO;

    public boolean canEdit() {
        return this == DRAFT;
    }

    public boolean canSend() {
        return this == DRAFT;
    }

    public boolean canAccept() {
        return this == SENT;
    }

    public boolean canReject() {
        return this == SENT;
    }

    public boolean canConvert() {
        return this == ACCEPTED;
    }

    public boolean canCancel() {
        return this == DRAFT || this == SENT;
    }
}
