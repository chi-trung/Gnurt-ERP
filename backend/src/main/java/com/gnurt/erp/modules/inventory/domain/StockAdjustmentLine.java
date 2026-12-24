package com.gnurt.erp.modules.inventory.domain;

import com.gnurt.erp.shared.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.UUID;

@Entity
@Table(name = "stock_adjustment_lines")
public class StockAdjustmentLine extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "adjustment_id", nullable = false)
    private StockAdjustment adjustment;

    @Column(name = "product_id", nullable = false)
    private UUID productId;

    @Column(name = "system_qty", nullable = false, precision = 19, scale = 4)
    private BigDecimal systemQty = BigDecimal.ZERO;

    @Column(name = "counted_qty", nullable = false, precision = 19, scale = 4)
    private BigDecimal countedQty = BigDecimal.ZERO;

    @Column(name = "variance_qty", nullable = false, precision = 19, scale = 4)
    private BigDecimal varianceQty = BigDecimal.ZERO;

    @Column(name = "unit_cost", nullable = false, precision = 19, scale = 4)
    private BigDecimal unitCost = BigDecimal.ZERO;

    protected StockAdjustmentLine() {
        // JPA
    }

    public StockAdjustmentLine(UUID productId, BigDecimal countedQty) {
        this.productId = productId;
        this.countedQty = countedQty;
    }

    void attachTo(StockAdjustment adjustment) {
        this.adjustment = adjustment;
    }

    public UUID getProductId() {
        return productId;
    }

    public BigDecimal getSystemQty() {
        return systemQty;
    }

    public BigDecimal getCountedQty() {
        return countedQty;
    }

    public BigDecimal getVarianceQty() {
        return varianceQty;
    }

    public BigDecimal getUnitCost() {
        return unitCost;
    }

    /** Snapshots the system quantity and derives the variance (counted − system). */
    public void recordSystemQty(BigDecimal currentOnHand) {
        this.systemQty = currentOnHand.setScale(4, RoundingMode.HALF_UP);
        this.varianceQty = countedQty.subtract(systemQty).setScale(4, RoundingMode.HALF_UP);
    }

    public void stampUnitCost(BigDecimal unitCost) {
        this.unitCost = unitCost;
    }
}
