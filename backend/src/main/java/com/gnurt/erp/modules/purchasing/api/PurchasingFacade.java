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

    /** Remaining ordered quantity on APPROVED / PARTIALLY_RECEIVED purchase orders (issue #104). */
    java.util.List<IncomingPoQty> findIncomingPurchaseOrderQty();

    record IncomingPoQty(UUID warehouseId, UUID productId, BigDecimal remainingQty) {
    }

    /** Creates a Draft Purchase Requisition from auto-reorder suggestions (issue #104). */
    RequisitionDraft createDraftRequisition(RequisitionDraftCommand command);

    record RequisitionDraftLine(UUID productId, BigDecimal qty, BigDecimal estimatedPrice) {
    }

    record RequisitionDraftCommand(UUID branchId, java.time.LocalDate neededDate, String notes,
                                   java.util.List<RequisitionDraftLine> lines) {
    }

    record RequisitionDraft(UUID id, String prNo) {
    }
}
