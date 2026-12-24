package com.gnurt.erp.modules.hrm.domain;

public enum LeaveStatus {
    PENDING,
    APPROVED,
    REJECTED,
    CANCELLED;

    public boolean canDecide() {
        return this == PENDING;
    }

    public boolean canCancel() {
        return this == PENDING;
    }
}
