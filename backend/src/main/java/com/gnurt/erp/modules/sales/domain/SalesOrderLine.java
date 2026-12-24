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
@Table(name = "sales_order_lines")
public class SalesOrderLine {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "so_id", nullable = false)
    private SalesOrder order;

    @Column(name = "product_id", nullable = false)
    private UUID productId;

    @Column(name = "ordered_qty", nullable = false, precision = 19, scale = 4)
    private BigDecimal orderedQty;

    @Column(name = "reserved_qty", nullable = false, precision = 19, scale = 4)
    private BigDecimal reservedQty = BigDecimal.ZERO;

    @Column(name = "delivered_qty", nullable = false, precision = 19, scale = 4)
    private BigDecimal deliveredQty = BigDecimal.ZERO;

    @Column(name = "unit_price", nullable = false, precision = 19, scale = 4)
    private BigDecimal unitPrice = BigDecimal.ZERO;

    @Column(name = "discount_rate", nullable = false, precision = 7, scale = 4)
    private BigDecimal discountRate = BigDecimal.ZERO;

    @Column(name = "tax_rate", nullable = false, precision = 7, scale = 4)
    private BigDecimal taxRate = BigDecimal.ZERO;

    @Column(name = "line_total", nullable = false, precision = 19, scale = 4)
    private BigDecimal lineTotal = BigDecimal.ZERO;

    protected SalesOrderLine() {
        // JPA
    }

    public SalesOrderLine(UUID productId, BigDecimal orderedQty, BigDecimal unitPrice,
                          BigDecimal discountRate, BigDecimal taxRate) {
        this.productId = productId;
        this.orderedQty = orderedQty.setScale(4, RoundingMode.HALF_UP);
        this.unitPrice = money(unitPrice);
        this.discountRate = rate(discountRate);
        this.taxRate = rate(taxRate);
        this.reservedQty = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        this.deliveredQty = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        recalculate();
    }

    @PrePersist
    protected void onCreate() {
        if (id == null) {
            id = UUID.randomUUID();
        }
    }

    void attachTo(SalesOrder order) {
        this.order = order;
    }

    public void updateValues(BigDecimal orderedQty, BigDecimal unitPrice, BigDecimal discountRate,
                             BigDecimal taxRate) {
        this.orderedQty = orderedQty.setScale(4, RoundingMode.HALF_UP);
        this.unitPrice = money(unitPrice);
        this.discountRate = rate(discountRate);
        this.taxRate = rate(taxRate);
        recalculate();
    }

    public void recalculate() {
        this.lineTotal = netAmount().add(taxAmount()).setScale(4, RoundingMode.HALF_UP);
    }

    public BigDecimal netAmount() {
        BigDecimal gross = orderedQty.multiply(unitPrice);
        BigDecimal discount = gross.multiply(discountRate).divide(BigDecimal.valueOf(100), 6, RoundingMode.HALF_UP);
        return gross.subtract(discount).setScale(4, RoundingMode.HALF_UP);
    }

    public BigDecimal discountAmount() {
        return orderedQty.multiply(unitPrice).multiply(discountRate)
                .divide(BigDecimal.valueOf(100), 4, RoundingMode.HALF_UP);
    }

    public BigDecimal taxAmount() {
        return netAmount().multiply(taxRate).divide(BigDecimal.valueOf(100), 4, RoundingMode.HALF_UP);
    }

    public UUID getId() {
        return id;
    }

    public UUID getProductId() {
        return productId;
    }

    public BigDecimal getOrderedQty() {
        return orderedQty;
    }

    public BigDecimal getReservedQty() {
        return reservedQty;
    }

    public BigDecimal getDeliveredQty() {
        return deliveredQty;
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

    public void reserveAll() {
        this.reservedQty = this.orderedQty;
    }

    public void releaseReservation() {
        this.reservedQty = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
    }

    /** Delivery confirmation: moves reserved quantity into delivered quantity. */
    public void registerDelivery(BigDecimal qty) {
        this.deliveredQty = deliveredQty.add(qty).setScale(4, RoundingMode.HALF_UP);
        BigDecimal remainingReserved = reservedQty.subtract(qty);
        this.reservedQty = remainingReserved.signum() < 0
                ? BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP)
                : remainingReserved.setScale(4, RoundingMode.HALF_UP);
    }

    public BigDecimal remainingToDeliver() {
        return orderedQty.subtract(deliveredQty).setScale(4, RoundingMode.HALF_UP);
    }

    private static BigDecimal money(BigDecimal value) {
        return (value == null ? BigDecimal.ZERO : value).setScale(4, RoundingMode.HALF_UP);
    }

    private static BigDecimal rate(BigDecimal value) {
        return (value == null ? BigDecimal.ZERO : value).setScale(4, RoundingMode.HALF_UP);
    }
}
