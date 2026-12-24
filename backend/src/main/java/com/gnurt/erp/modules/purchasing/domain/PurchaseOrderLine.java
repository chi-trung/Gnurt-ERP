package com.gnurt.erp.modules.purchasing.domain;

import com.fasterxml.jackson.annotation.JsonIgnore;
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
@Table(name = "purchase_order_lines")
public class PurchaseOrderLine extends BaseEntity {

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "po_id", nullable = false)
    private PurchaseOrder order;

    @Column(name = "product_id", nullable = false)
    private UUID productId;

    @Column(name = "ordered_qty", nullable = false, precision = 19, scale = 4)
    private BigDecimal orderedQty;

    @Column(name = "received_qty", nullable = false, precision = 19, scale = 4)
    private BigDecimal receivedQty = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);

    @Column(name = "unit_price", nullable = false, precision = 19, scale = 4)
    private BigDecimal unitPrice = BigDecimal.ZERO;

    @Column(name = "discount_rate", nullable = false, precision = 7, scale = 4)
    private BigDecimal discountRate = BigDecimal.ZERO;

    @Column(name = "tax_rate", nullable = false, precision = 7, scale = 4)
    private BigDecimal taxRate = BigDecimal.ZERO;

    @Column(name = "line_total", nullable = false, precision = 19, scale = 4)
    private BigDecimal lineTotal = BigDecimal.ZERO;

    protected PurchaseOrderLine() {
        // JPA
    }

    public PurchaseOrderLine(UUID productId, BigDecimal orderedQty, BigDecimal unitPrice,
                             BigDecimal discountRate, BigDecimal taxRate) {
        this.productId = productId;
        this.orderedQty = orderedQty.setScale(4, RoundingMode.HALF_UP);
        this.unitPrice = (unitPrice == null ? BigDecimal.ZERO : unitPrice).setScale(4, RoundingMode.HALF_UP);
        this.discountRate = (discountRate == null ? BigDecimal.ZERO : discountRate).setScale(4, RoundingMode.HALF_UP);
        this.taxRate = (taxRate == null ? BigDecimal.ZERO : taxRate).setScale(4, RoundingMode.HALF_UP);
        this.receivedQty = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        recalculate();
    }

    void attachTo(PurchaseOrder order) {
        this.order = order;
    }

    /** In-place edit of a draft PO line (keeps the row so the unique key never collides). */
    public void updateValues(BigDecimal orderedQty, BigDecimal unitPrice, BigDecimal discountRate,
                             BigDecimal taxRate) {
        this.orderedQty = orderedQty.setScale(4, RoundingMode.HALF_UP);
        this.unitPrice = (unitPrice == null ? BigDecimal.ZERO : unitPrice).setScale(4, RoundingMode.HALF_UP);
        this.discountRate = (discountRate == null ? BigDecimal.ZERO : discountRate).setScale(4, RoundingMode.HALF_UP);
        this.taxRate = (taxRate == null ? BigDecimal.ZERO : taxRate).setScale(4, RoundingMode.HALF_UP);
        recalculate();
    }

    /** lineGross = qty*price; net = gross*(1-discount%); tax = net*tax%; lineTotal = net+tax. */
    public void recalculate() {
        BigDecimal gross = orderedQty.multiply(unitPrice);
        BigDecimal discount = gross.multiply(discountRate).divide(BigDecimal.valueOf(100), 6, RoundingMode.HALF_UP);
        BigDecimal net = gross.subtract(discount);
        BigDecimal tax = net.multiply(taxRate).divide(BigDecimal.valueOf(100), 6, RoundingMode.HALF_UP);
        this.lineTotal = net.add(tax).setScale(4, RoundingMode.HALF_UP);
    }

    public BigDecimal netAmount() {
        BigDecimal gross = orderedQty.multiply(unitPrice);
        BigDecimal discount = gross.multiply(discountRate).divide(BigDecimal.valueOf(100), 6, RoundingMode.HALF_UP);
        return gross.subtract(discount).setScale(4, RoundingMode.HALF_UP);
    }

    public BigDecimal discountAmount() {
        BigDecimal gross = orderedQty.multiply(unitPrice);
        return gross.multiply(discountRate).divide(BigDecimal.valueOf(100), 4, RoundingMode.HALF_UP);
    }

    public BigDecimal taxAmount() {
        return netAmount().multiply(taxRate).divide(BigDecimal.valueOf(100), 4, RoundingMode.HALF_UP);
    }

    public UUID getProductId() {
        return productId;
    }

    public BigDecimal getOrderedQty() {
        return orderedQty;
    }

    public BigDecimal getReceivedQty() {
        return receivedQty;
    }

    public BigDecimal getUnitPrice() {
        return unitPrice;
    }

    public BigDecimal getDiscountRate() {
        return discountRate;
    }

    public BigDecimal getTaxRate() {
        return taxRate;
    }

    public BigDecimal getLineTotal() {
        return lineTotal;
    }

    public BigDecimal remainingQty() {
        return orderedQty.subtract(receivedQty);
    }

    /** Registers a receipt against this line and recalculates PO totals (used by GRN, issue #25). */
    public void registerReceipt(BigDecimal qty) {
        this.receivedQty = receivedQty.add(qty).setScale(4, RoundingMode.HALF_UP);
    }
}
