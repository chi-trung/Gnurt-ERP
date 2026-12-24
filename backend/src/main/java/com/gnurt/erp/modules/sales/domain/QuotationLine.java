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
@Table(name = "quotation_lines")
public class QuotationLine {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "qt_id", nullable = false)
    private Quotation quotation;

    @Column(name = "product_id", nullable = false)
    private UUID productId;

    @Column(name = "qty", nullable = false, precision = 19, scale = 4)
    private BigDecimal qty;

    @Column(name = "unit_price", nullable = false, precision = 19, scale = 4)
    private BigDecimal unitPrice = BigDecimal.ZERO;

    @Column(name = "discount_rate", nullable = false, precision = 7, scale = 4)
    private BigDecimal discountRate = BigDecimal.ZERO;

    @Column(name = "tax_rate", nullable = false, precision = 7, scale = 4)
    private BigDecimal taxRate = BigDecimal.ZERO;

    @Column(name = "line_total", nullable = false, precision = 19, scale = 4)
    private BigDecimal lineTotal = BigDecimal.ZERO;

    protected QuotationLine() {
        // JPA
    }

    public QuotationLine(UUID productId, BigDecimal qty, BigDecimal unitPrice,
                         BigDecimal discountRate, BigDecimal taxRate) {
        this.productId = productId;
        this.qty = qty.setScale(4, RoundingMode.HALF_UP);
        this.unitPrice = money(unitPrice);
        this.discountRate = money(discountRate);
        this.taxRate = money(taxRate);
        recalculate();
    }

    @PrePersist
    protected void onCreate() {
        if (id == null) {
            id = UUID.randomUUID();
        }
    }

    void attachTo(Quotation quotation) {
        this.quotation = quotation;
    }

    public void recalculate() {
        this.lineTotal = netAmount().add(taxAmount()).setScale(4, RoundingMode.HALF_UP);
    }

    public BigDecimal netAmount() {
        BigDecimal gross = qty.multiply(unitPrice);
        BigDecimal discount = gross.multiply(discountRate).divide(BigDecimal.valueOf(100), 6, RoundingMode.HALF_UP);
        return gross.subtract(discount).setScale(4, RoundingMode.HALF_UP);
    }

    public BigDecimal discountAmount() {
        return qty.multiply(unitPrice).multiply(discountRate)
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

    public BigDecimal getQty() {
        return qty;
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

    private static BigDecimal money(BigDecimal value) {
        return (value == null ? BigDecimal.ZERO : value).setScale(4, RoundingMode.HALF_UP);
    }
}
