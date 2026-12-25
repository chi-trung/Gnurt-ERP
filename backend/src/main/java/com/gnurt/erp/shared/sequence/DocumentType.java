package com.gnurt.erp.shared.sequence;

/**
 * Document numbering catalogue (docs/02-business-flows.md §4).
 */
public enum DocumentType {

    PURCHASE_REQUISITION("PR"),
    REQUEST_FOR_QUOTATION("RFQ"),
    BANK_STATEMENT("BST"),
    PURCHASE_ORDER("PO"),
    GOODS_RECEIPT_NOTE("GRN"),
    SUPPLIER_BILL("BILL"),
    SUPPLIER_PAYMENT("PAY"),
    SALES_QUOTATION("QT"),
    SALES_ORDER("SO"),
    DELIVERY_ORDER("DO"),
    SALES_INVOICE("INV"),
    CUSTOMER_RECEIPT("RCP"),
    SALES_RETURN("SRN"),
    STOCK_TRANSFER("TRF"),
    STOCK_ADJUSTMENT("ADJ"),
    JOURNAL_ENTRY("JE"),
    PAYROLL_RUN("PAYR");

    private final String prefix;

    DocumentType(String prefix) {
        this.prefix = prefix;
    }

    public String prefix() {
        return prefix;
    }
}
