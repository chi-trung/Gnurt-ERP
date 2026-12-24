package com.gnurt.erp.modules.sales.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.UUID;

@Entity
@Table(name = "delivery_order_lines")
public class DeliveryOrderLine {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "do_id", nullable = false)
    private DeliveryOrder order;

    @Column(name = "so_line_id", nullable = false)
    private UUID soLineId;

    @Column(name = "product_id", nullable = false)
    private UUID productId;

    @Column(name = "delivered_qty", nullable = false, precision = 19, scale = 4)
    private BigDecimal deliveredQty;

    /** Stamped with the warehouse moving average cost when the DO is confirmed. */
    @Column(name = "unit_cost", nullable = false, precision = 19, scale = 4)
    private BigDecimal unitCost = BigDecimal.ZERO;

    protected DeliveryOrderLine() {
        // JPA
    }

    public DeliveryOrderLine(UUID soLineId, UUID productId, BigDecimal deliveredQty) {
        this.soLineId = soLineId;
        this.productId = productId;
        this.deliveredQty = deliveredQty.setScale(4, RoundingMode.HALF_UP);
    }

    @PrePersist
    protected void onCreate() {
        if (id == null) {
            id = UUID.randomUUID();
        }
    }

    void attachTo(DeliveryOrder order) {
        this.order = order;
    }

    public UUID getId() {
        return id;
    }

    public UUID getSoLineId() {
        return soLineId;
    }

    public UUID getProductId() {
        return productId;
    }

    public BigDecimal getDeliveredQty() {
        return deliveredQty;
    }

    public BigDecimal getUnitCost() {
        return unitCost;
    }

    public void stampUnitCost(BigDecimal unitCost) {
        this.unitCost = unitCost.setScale(4, RoundingMode.HALF_UP);
    }
}
