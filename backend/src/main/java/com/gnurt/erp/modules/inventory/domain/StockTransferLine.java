package com.gnurt.erp.modules.inventory.domain;

import com.gnurt.erp.shared.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "stock_transfer_lines")
public class StockTransferLine extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "transfer_id", nullable = false)
    private StockTransfer transfer;

    @Column(name = "product_id", nullable = false)
    private UUID productId;

    @Column(name = "qty", nullable = false, precision = 19, scale = 4)
    private BigDecimal qty;

    /** Stamped with the source warehouse MAC when the transfer is completed. */
    @Column(name = "unit_cost", nullable = false, precision = 19, scale = 4)
    private BigDecimal unitCost = BigDecimal.ZERO;

    protected StockTransferLine() {
        // JPA
    }

    public StockTransferLine(UUID productId, BigDecimal qty) {
        this.productId = productId;
        this.qty = qty;
    }

    void attachTo(StockTransfer transfer) {
        this.transfer = transfer;
    }

    public UUID getProductId() {
        return productId;
    }

    public BigDecimal getQty() {
        return qty;
    }

    public BigDecimal getUnitCost() {
        return unitCost;
    }

    public void stampUnitCost(BigDecimal unitCost) {
        this.unitCost = unitCost;
    }
}
