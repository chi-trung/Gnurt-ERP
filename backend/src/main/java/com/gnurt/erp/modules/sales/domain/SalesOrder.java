package com.gnurt.erp.modules.sales.domain;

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
 * Sales Order with credit-limit check, stock reservation and delivery tracking
 * (docs/02-business-flows.md §2.5, docs/design/issue-11-sales-qt-so-api.md).
 */
@Entity
@Table(name = "sales_orders")
public class SalesOrder extends AuditableEntity {

    @Column(name = "so_no", nullable = false, unique = true, length = 64)
    private String soNo;

    @Column(name = "qt_id")
    private UUID qtId;

    @Column(name = "customer_id", nullable = false)
    private UUID customerId;

    @Column(name = "warehouse_id", nullable = false)
    private UUID warehouseId;

    @Column(name = "salesperson_id")
    private UUID salespersonId;

    @Column(name = "order_date", nullable = false)
    private LocalDate orderDate;

    @Column(name = "expected_delivery_date")
    private LocalDate expectedDeliveryDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 24)
    private SalesOrderStatus status = SalesOrderStatus.DRAFT;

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
    private List<SalesOrderLine> lines = new ArrayList<>();

    protected SalesOrder() {
        // JPA
    }

    public SalesOrder(String soNo, UUID qtId, UUID customerId, UUID warehouseId, UUID salespersonId,
                      LocalDate orderDate, LocalDate expectedDeliveryDate, String notes) {
        this.soNo = soNo;
        this.qtId = qtId;
        this.customerId = customerId;
        this.warehouseId = warehouseId;
        this.salespersonId = salespersonId;
        this.orderDate = orderDate;
        this.expectedDeliveryDate = expectedDeliveryDate;
        this.notes = notes;
        this.status = SalesOrderStatus.DRAFT;
    }

    public String getSoNo() {
        return soNo;
    }

    public UUID getQtId() {
        return qtId;
    }

    public UUID getCustomerId() {
        return customerId;
    }

    public UUID getWarehouseId() {
        return warehouseId;
    }

    public UUID getSalespersonId() {
        return salespersonId;
    }

    public LocalDate getOrderDate() {
        return orderDate;
    }

    public LocalDate getExpectedDeliveryDate() {
        return expectedDeliveryDate;
    }

    public SalesOrderStatus getStatus() {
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

    public List<SalesOrderLine> getLines() {
        return lines;
    }

    public void update(UUID customerId, UUID warehouseId, LocalDate expectedDeliveryDate, String notes) {
        if (!status.canEdit()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Sales order can only be edited in DRAFT or REJECTED (status " + status + ")");
        }
        if (customerId != null) {
            this.customerId = customerId;
        }
        if (warehouseId != null) {
            this.warehouseId = warehouseId;
        }
        if (expectedDeliveryDate != null) {
            this.expectedDeliveryDate = expectedDeliveryDate;
        }
        if (notes != null) {
            this.notes = notes;
        }
    }

    public void replaceLines(List<SalesOrderLine> newLines) {
        if (!status.canEdit()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Sales order can only be edited in DRAFT or REJECTED (status " + status + ")");
        }
        lines.clear();
        newLines.forEach(line -> {
            line.attachTo(this);
            lines.add(line);
        });
        recalculateTotals();
    }

    public void addLine(SalesOrderLine line) {
        line.attachTo(this);
        lines.add(line);
    }

    public void removeLine(UUID productId) {
        lines.removeIf(line -> line.getProductId().equals(productId));
    }

    public void recalculateTotals() {
        this.subtotal = lines.stream().map(SalesOrderLine::netAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add).setScale(4, RoundingMode.HALF_UP);
        this.discountAmount = lines.stream().map(SalesOrderLine::discountAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add).setScale(4, RoundingMode.HALF_UP);
        this.taxAmount = lines.stream().map(SalesOrderLine::taxAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add).setScale(4, RoundingMode.HALF_UP);
        this.totalAmount = subtotal.add(taxAmount).setScale(4, RoundingMode.HALF_UP);
    }

    public void submit() {
        if (!status.canSubmit()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Cannot submit a sales order in status " + status);
        }
        if (lines.isEmpty()) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "A sales order needs at least one line");
        }
        this.status = SalesOrderStatus.PENDING_APPROVAL;
    }

    public void approve(UUID actorId) {
        if (!status.canApprove()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Cannot approve a sales order in status " + status);
        }
        this.status = SalesOrderStatus.APPROVED;
        this.approvedBy = actorId;
        this.approvedAt = Instant.now();
    }

    public void reject(UUID actorId, String reason) {
        if (!status.canApprove()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Cannot reject a sales order in status " + status);
        }
        if (reason == null || reason.isBlank()) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "A rejection reason is required",
                    List.of(new AppException.FieldIssue("reason", "Reason must not be blank")));
        }
        this.status = SalesOrderStatus.REJECTED;
        this.approvedBy = actorId;
        this.approvedAt = Instant.now();
    }

    /** Cancelling is allowed until a delivery order is confirmed (no delivered quantity yet). */
    public void cancel() {
        if (!status.canCancel()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Cannot cancel a sales order in status " + status);
        }
        boolean anyDelivered = lines.stream().anyMatch(line -> line.getDeliveredQty().signum() > 0);
        if (anyDelivered) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Cannot cancel a sales order with confirmed deliveries");
        }
        this.status = SalesOrderStatus.CANCELLED;
    }

    public void markReserved() {
        lines.forEach(SalesOrderLine::reserveAll);
    }

    public void releaseReserved() {
        lines.forEach(SalesOrderLine::releaseReservation);
    }

    /** Recomputes delivered status after a delivery order is confirmed (issue #29). */
    public void refreshDeliveryStatus() {
        boolean allDelivered = !lines.isEmpty() && lines.stream()
                .allMatch(line -> line.getDeliveredQty().compareTo(line.getOrderedQty()) >= 0);
        boolean anyDelivered = lines.stream().anyMatch(line -> line.getDeliveredQty().signum() > 0);
        if (allDelivered) {
            this.status = SalesOrderStatus.DELIVERED;
        } else if (anyDelivered) {
            this.status = SalesOrderStatus.PARTIALLY_DELIVERED;
        }
    }
}
