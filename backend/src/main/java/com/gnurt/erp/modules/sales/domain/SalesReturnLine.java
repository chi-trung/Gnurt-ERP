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
@Table(name = "sales_return_lines")
public class SalesReturnLine {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "return_id", nullable = false)
    private SalesReturn salesReturn;

    @Column(name = "do_line_id", nullable = false)
    private UUID doLineId;

    @Column(name = "product_id", nullable = false)
    private UUID productId;

    @Column(name = "returned_qty", nullable = false, precision = 19, scale = 4)
    private BigDecimal returnedQty;

    /** Original delivery order unit cost (so COGS reverses cleanly). */
    @Column(name = "unit_cost", nullable = false, precision = 19, scale = 4)
    private BigDecimal unitCost = BigDecimal.ZERO;

    protected SalesReturnLine() {
        // JPA
    }

    public SalesReturnLine(UUID doLineId, UUID productId, BigDecimal returnedQty, BigDecimal unitCost) {
        this.doLineId = doLineId;
        this.productId = productId;
        this.returnedQty = returnedQty.setScale(4, RoundingMode.HALF_UP);
        this.unitCost = (unitCost == null ? BigDecimal.ZERO : unitCost).setScale(4, RoundingMode.HALF_UP);
    }

    @PrePersist
    protected void onCreate() {
        if (id == null) {
            id = UUID.randomUUID();
        }
    }

    void attachTo(SalesReturn salesReturn) {
        this.salesReturn = salesReturn;
    }

    public UUID getId() {
        return id;
    }

    public UUID getDoLineId() {
        return doLineId;
    }

    public UUID getProductId() {
        return productId;
    }

    public BigDecimal getReturnedQty() {
        return returnedQty;
    }

    public BigDecimal getUnitCost() {
        return unitCost;
    }

    public BigDecimal totalCost() {
        return returnedQty.multiply(unitCost).setScale(4, RoundingMode.HALF_UP);
    }
}
