package com.gnurt.erp.modules.purchasing.domain;

/** RFQ lifecycle (issue #102): DRAFT -> OPEN -> AWARDED, or CANCELLED. */
public enum RfqStatus {
    DRAFT, OPEN, AWARDED, CANCELLED
}
