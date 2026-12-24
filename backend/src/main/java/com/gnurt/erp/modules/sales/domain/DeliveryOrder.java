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
 * Delivery Order (docs/02-business-flows.md §1.2 & §2.6, docs/design/issue-29-delivery-invoice-return-api.md).
 */
@Entity
@Table(name = "delivery_orders")
public class DeliveryOrder extends AuditableEntity {

    @Column(name = "do_no", nullable = false, unique = true, length = 64)
    private String doNo;

    @Column(name = "so_id", nullable = false)
    private UUID soId;

    @Column(name = "customer_id", nullable = false)
    private UUID customerId;

    @Column(name = "warehouse_id", nullable = false)
    private UUID warehouseId;

    @Column(name = "delivery_date", nullable = false)
    private LocalDate deliveryDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private DeliveryOrderStatus status = DeliveryOrderStatus.DRAFT;

    @Column(name = "shipping_address")
    private String shippingAddress;

    @Column(name = "notes")
    private String notes;

    @Column(name = "confirmed_by")
    private UUID confirmedBy;

    @Column(name = "confirmed_at")
    private Instant confirmedAt;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<DeliveryOrderLine> lines = new ArrayList<>();

    protected DeliveryOrder() {
        // JPA
    }

    public DeliveryOrder(String doNo, UUID soId, UUID customerId, UUID warehouseId,
                         LocalDate deliveryDate, String shippingAddress, String notes) {
        this.doNo = doNo;
        this.soId = soId;
        this.customerId = customerId;
        this.warehouseId = warehouseId;
        this.deliveryDate = deliveryDate;
        this.shippingAddress = shippingAddress;
        this.notes = notes;
        this.status = DeliveryOrderStatus.DRAFT;
    }

    public String getDoNo() {
        return doNo;
    }

    public UUID getSoId() {
        return soId;
    }

    public UUID getCustomerId() {
        return customerId;
    }

    public UUID getWarehouseId() {
        return warehouseId;
    }

    public LocalDate getDeliveryDate() {
        return deliveryDate;
    }

    public DeliveryOrderStatus getStatus() {
        return status;
    }

    public String getShippingAddress() {
        return shippingAddress;
    }

    public String getNotes() {
        return notes;
    }

    public UUID getConfirmedBy() {
        return confirmedBy;
    }

    public Instant getConfirmedAt() {
        return confirmedAt;
    }

    public long getVersion() {
        return version;
    }

    public List<DeliveryOrderLine> getLines() {
        return lines;
    }

    public void update(LocalDate deliveryDate, String shippingAddress, String notes) {
        if (!status.canEdit()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Delivery order can only be edited in DRAFT (status " + status + ")");
        }
        if (deliveryDate != null) {
            this.deliveryDate = deliveryDate;
        }
        if (shippingAddress != null) {
            this.shippingAddress = shippingAddress;
        }
        if (notes != null) {
            this.notes = notes;
        }
    }

    public void replaceLines(List<DeliveryOrderLine> newLines) {
        if (!status.canEdit()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Delivery order can only be edited in DRAFT (status " + status + ")");
        }
        lines.clear();
        newLines.forEach(line -> {
            line.attachTo(this);
            lines.add(line);
        });
    }

    public void confirm(UUID actorId) {
        if (!status.canConfirm()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Cannot confirm a delivery order in status " + status);
        }
        if (lines.isEmpty()) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "A delivery order needs at least one line");
        }
        this.status = DeliveryOrderStatus.CONFIRMED;
        this.confirmedBy = actorId;
        this.confirmedAt = Instant.now();
    }

    public void cancel() {
        if (!status.canCancel()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Cannot cancel a delivery order in status " + status);
        }
        this.status = DeliveryOrderStatus.CANCELLED;
    }

    public BigDecimal totalCost() {
        return lines.stream()
                .map(line -> line.getDeliveredQty().multiply(line.getUnitCost()))
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(4, RoundingMode.HALF_UP);
    }
}
