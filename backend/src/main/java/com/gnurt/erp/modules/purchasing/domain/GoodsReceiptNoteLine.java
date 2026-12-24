package com.gnurt.erp.modules.purchasing.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.UUID;

@Entity
@Table(name = "goods_receipt_note_lines")
public class GoodsReceiptNoteLine {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "grn_id", nullable = false)
    private GoodsReceiptNote note;

    @Column(name = "po_line_id", nullable = false)
    private UUID poLineId;

    @Column(name = "product_id", nullable = false)
    private UUID productId;

    @Column(name = "received_qty", nullable = false, precision = 19, scale = 4)
    private BigDecimal receivedQty;

    @Column(name = "unit_cost", nullable = false, precision = 19, scale = 4)
    private BigDecimal unitCost = BigDecimal.ZERO;

    protected GoodsReceiptNoteLine() {
        // JPA
    }

    public GoodsReceiptNoteLine(UUID poLineId, UUID productId, BigDecimal receivedQty, BigDecimal unitCost) {
        this.poLineId = poLineId;
        this.productId = productId;
        this.receivedQty = receivedQty.setScale(4, RoundingMode.HALF_UP);
        this.unitCost = (unitCost == null ? BigDecimal.ZERO : unitCost).setScale(4, RoundingMode.HALF_UP);
    }

    @PrePersist
    protected void onCreate() {
        if (id == null) {
            id = UUID.randomUUID();
        }
    }

    void attachTo(GoodsReceiptNote note) {
        this.note = note;
    }

    public UUID getId() {
        return id;
    }

    public UUID getPoLineId() {
        return poLineId;
    }

    public UUID getProductId() {
        return productId;
    }

    public BigDecimal getReceivedQty() {
        return receivedQty;
    }

    public BigDecimal getUnitCost() {
        return unitCost;
    }

    public void stampUnitCost(BigDecimal unitCost) {
        this.unitCost = unitCost;
    }

    public BigDecimal totalCost() {
        return receivedQty.multiply(unitCost).setScale(4, RoundingMode.HALF_UP);
    }
}
