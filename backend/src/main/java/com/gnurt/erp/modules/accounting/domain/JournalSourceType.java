package com.gnurt.erp.modules.accounting.domain;

/**
 * Origin of a journal entry (docs/03-database-erd.md V6 — journal_entries.source_type).
 */
public enum JournalSourceType {
    MANUAL,
    GRN,
    BILL,
    SUPPLIER_PAYMENT,
    DO,
    INVOICE,
    CUSTOMER_RECEIPT,
    SALES_RETURN,
    STOCK_ADJ,
    PAYROLL
}
