package com.gnurt.erp.modules.hrm.domain;

/**
 * Payroll run workflow (docs/02-business-flows.md §1.4): DRAFT → APPROVED → POSTED → PAID.
 */
public enum PayrollStatus {
    DRAFT,
    APPROVED,
    POSTED,
    PAID;

    public boolean canApprove() {
        return this == DRAFT;
    }

    public boolean canPost() {
        return this == APPROVED;
    }

    public boolean canPay() {
        return this == POSTED;
    }
}
