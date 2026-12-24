package com.gnurt.erp.modules.accounting.domain;

public enum PaymentStatus {
    DRAFT,
    POSTED,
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
