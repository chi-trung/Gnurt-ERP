package com.gnurt.erp.modules.inventory.domain;

/**
 * Stock transfer state machine (docs/02-business-flows.md):
 * {@code DRAFT → COMPLETED | CANCELLED}.
 */
public enum TransferStatus {
    DRAFT,
    COMPLETED,
    CANCELLED;

    public boolean canEdit() {
        return this == DRAFT;
    }

    public boolean canComplete() {
        return this == DRAFT;
    }

    public boolean canCancel() {
        return this == DRAFT;
    }
}
