package com.gnurt.erp.modules.purchasing.domain;

import com.gnurt.erp.shared.domain.AuditableEntity;
import com.gnurt.erp.shared.exception.AppException;
import com.gnurt.erp.shared.exception.ErrorCode;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Purchase Order with enforced state machine and recalculated totals
 * (docs/02-business-flows.md §2.2, docs/design/issue-8-purchasing-pr-po-api.md).
 */
@Entity
@Table(name = "purchase_orders")
public class PurchaseOrder extends AuditableEntity {

    @Column(name = "po_no", nullable = false, unique = true, length = 64)
    private String poNo;

    @Column(name = "pr_id")
    private UUID prId;

    @Column(name = "supplier_id", nullable = false)
    private UUID supplierId;

    @Column(name = "warehouse_id", nullable = false)
    private UUID warehouseId;

    @Column(name = "order_date", nullable = false)
    private LocalDate orderDate;

    @Column(name = "expected_date")
    private LocalDate expectedDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private PoStatus status = PoStatus.DRAFT;

    @Column(name = "subtotal", nullable = false, precision = 19, scale = 4)
    private BigDecimal subtotal = BigDecimal.ZERO;

    @Column(name = "discount_amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal discountAmount = BigDecimal.ZERO;

    @Column(name = "tax_amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal taxAmount = BigDecimal.ZERO;

    @Column(name = "total_amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal totalAmount = BigDecimal.ZERO;

    @Column(name = "notes")
    private String notes;

    @Column(name = "approved_by")
    private UUID approvedBy;

    @Column(name = "approved_at")
    private Instant approvedAt;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<PurchaseOrderLine> lines = new ArrayList<>();

    protected PurchaseOrder() {
        // JPA
    }

    public PurchaseOrder(String poNo, UUID prId, UUID supplierId, UUID warehouseId,
                         LocalDate orderDate, LocalDate expectedDate, String notes) {
        this.poNo = poNo;
        this.prId = prId;
        this.supplierId = supplierId;
        this.warehouseId = warehouseId;
        this.orderDate = orderDate;
        this.expectedDate = expectedDate;
        this.notes = notes;
        this.status = PoStatus.DRAFT;
    }

    public String getPoNo() {
        return poNo;
    }

    public UUID getPrId() {
        return prId;
    }

    public UUID getSupplierId() {
        return supplierId;
    }

    public UUID getWarehouseId() {
        return warehouseId;
    }

    public LocalDate getOrderDate() {
        return orderDate;
    }

    public LocalDate getExpectedDate() {
        return expectedDate;
    }

    public PoStatus getStatus() {
        return status;
    }

    public BigDecimal getSubtotal() {
        return subtotal;
    }

    public BigDecimal getDiscountAmount() {
        return discountAmount;
    }

    public BigDecimal getTaxAmount() {
        return taxAmount;
    }

    public BigDecimal getTotalAmount() {
        return totalAmount;
    }

    public String getNotes() {
        return notes;
    }

    public UUID getApprovedBy() {
        return approvedBy;
    }

    public Instant getApprovedAt() {
        return approvedAt;
    }

    public long getVersion() {
        return version;
    }

    public List<PurchaseOrderLine> getLines() {
        return lines;
    }

    public void update(UUID supplierId, UUID warehouseId, LocalDate expectedDate, String notes) {
        if (!status.canEdit()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Cannot edit a purchase order in status " + status);
        }
        if (supplierId != null) {
            this.supplierId = supplierId;
        }
        if (warehouseId != null) {
            this.warehouseId = warehouseId;
        }
        if (expectedDate != null) {
            this.expectedDate = expectedDate;
        }
        if (notes != null) {
            this.notes = notes;
        }
    }

    public void replaceLines(List<PurchaseOrderLine> newLines) {
        if (!status.canEdit()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Cannot edit a purchase order in status " + status);
        }
        lines.clear();
        newLines.forEach(line -> {
            line.attachTo(this);
            lines.add(line);
        });
        recalculateTotals();
    }

    public void addLine(PurchaseOrderLine line) {
        line.attachTo(this);
        lines.add(line);
    }

    public void removeLine(UUID productId) {
        lines.removeIf(line -> line.getProductId().equals(productId));
    }

    public void recalculateTotals() {
        this.subtotal = lines.stream().map(PurchaseOrderLine::netAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add).setScale(4, RoundingMode.HALF_UP);
        this.discountAmount = lines.stream().map(PurchaseOrderLine::discountAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add).setScale(4, RoundingMode.HALF_UP);
        this.taxAmount = lines.stream().map(PurchaseOrderLine::taxAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add).setScale(4, RoundingMode.HALF_UP);
        this.totalAmount = subtotal.add(taxAmount).setScale(4, RoundingMode.HALF_UP);
    }

    public void submit() {
        if (!status.canSubmit()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Cannot submit a purchase order in status " + status);
        }
        if (lines.isEmpty()) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "A purchase order needs at least one line");
        }
        this.status = PoStatus.PENDING_APPROVAL;
    }

    public void approve(UUID actorId) {
        if (!status.canApprove()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Cannot approve a purchase order in status " + status);
        }
        this.status = PoStatus.APPROVED;
        this.approvedBy = actorId;
        this.approvedAt = Instant.now();
    }

    public void reject(UUID actorId, String reason) {
        if (!status.canApprove()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Cannot reject a purchase order in status " + status);
        }
        requireReason(reason);
        this.status = PoStatus.REJECTED;
        this.approvedBy = actorId;
        this.approvedAt = Instant.now();
    }

    public void cancel() {
        if (!status.canCancel()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Cannot cancel a purchase order in status " + status);
        }
        // Cancel guard: once any goods receipt is confirmed (received_qty > 0) it cannot be cancelled.
        boolean hasReceipts = lines.stream().anyMatch(line -> line.getReceivedQty().signum() > 0);
        if (hasReceipts) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Cannot cancel a purchase order that already has confirmed goods receipts");
        }
        this.status = PoStatus.CANCELLED;
    }

    /** Called by the GRN flow (issue #25) after registering receipts on the lines. */
    public void refreshReceiptStatus() {
        boolean allReceived = !lines.isEmpty() && lines.stream()
                .allMatch(line -> line.getReceivedQty().compareTo(line.getOrderedQty()) >= 0);
        boolean anyReceived = lines.stream().anyMatch(line -> line.getReceivedQty().signum() > 0);
        if (allReceived) {
            this.status = PoStatus.RECEIVED;
        } else if (anyReceived) {
            this.status = PoStatus.PARTIALLY_RECEIVED;
        }
    }

    public void close() {
        if (status != PoStatus.RECEIVED) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Only RECEIVED purchase orders can be closed (status " + status + ")");
        }
        this.status = PoStatus.CLOSED;
    }

    private void requireReason(String reason) {
        if (reason == null || reason.isBlank()) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "A reason is required",
                    List.of(new AppException.FieldIssue("reason", "Reason must not be blank")));
        }
    }
}
