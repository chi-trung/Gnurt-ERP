package com.gnurt.erp.modules.purchasing.domain;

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
@Table(name = "purchase_requisition_lines")
public class PurchaseRequisitionLine extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "pr_id", nullable = false)
    private PurchaseRequisition requisition;

    @Column(name = "product_id", nullable = false)
    private UUID productId;

    @Column(name = "qty", nullable = false, precision = 19, scale = 4)
    private BigDecimal qty;

    @Column(name = "estimated_price", nullable = false, precision = 19, scale = 4)
    private BigDecimal estimatedPrice = BigDecimal.ZERO;

    @Column(name = "notes")
    private String notes;

    protected PurchaseRequisitionLine() {
        // JPA
    }

    public PurchaseRequisitionLine(UUID productId, BigDecimal qty, BigDecimal estimatedPrice, String notes) {
        this.productId = productId;
        this.qty = qty.setScale(4, RoundingMode.HALF_UP);
        this.estimatedPrice = (estimatedPrice == null ? BigDecimal.ZERO : estimatedPrice)
                .setScale(4, RoundingMode.HALF_UP);
        this.notes = notes;
    }

    void attachTo(PurchaseRequisition requisition) {
        this.requisition = requisition;
    }

    public UUID getProductId() {
        return productId;
    }

    public BigDecimal getQty() {
        return qty;
    }

    public BigDecimal getEstimatedPrice() {
        return estimatedPrice;
    }

    public String getNotes() {
        return notes;
    }
}
