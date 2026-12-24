package com.gnurt.erp.modules.sales.api;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Public boundary of the sales module consumed by accounting for AR receipt allocations
 * (issue #27). Accounting never imports sales entities or repositories.
 */
public interface SalesFacade {

    /** Current AR state of an invoice so the payment can validate the allocation. */
    InvoiceState findInvoice(UUID invoiceId);

    /** Applies a customer receipt allocation: updates paid_amount and PARTIALLY_PAID / PAID. */
    void applyInvoicePayment(UUID invoiceId, BigDecimal amount);

    record InvoiceState(UUID id, String invoiceNo, UUID customerId, BigDecimal totalAmount,
                        BigDecimal paidAmount, String status) {
    }
}
