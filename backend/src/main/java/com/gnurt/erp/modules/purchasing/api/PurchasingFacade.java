package com.gnurt.erp.modules.purchasing.api;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Public boundary of the purchasing module consumed by accounting for AP payment allocations
 * (issue #27).
 */
public interface PurchasingFacade {

    BillState findBill(UUID billId);

    /** Applies a supplier payment allocation: updates paid_amount and PARTIALLY_PAID / PAID. */
    void applyBillPayment(UUID billId, BigDecimal amount);

    record BillState(UUID id, String billNo, UUID supplierId, BigDecimal totalAmount,
                     BigDecimal paidAmount, String status) {
    }

    /** Outstanding payables for the AP aging report (issue #28). */
    java.util.List<OpenPayable> findOpenPayables();

    record OpenPayable(UUID billId, UUID supplierId, java.time.LocalDate dueDate,
                       BigDecimal outstanding) {
    }
}
