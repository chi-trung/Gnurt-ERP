package com.gnurt.erp.modules.accounting.domain;

/** CASH maps to account 1010, BANK_TRANSFER to 1020 (docs/02-business-flows.md §3). */
public enum PaymentMethod {
    CASH,
    BANK_TRANSFER;

    public String cashAccountCode() {
        return this == CASH ? "1010" : "1020";
    }
}
