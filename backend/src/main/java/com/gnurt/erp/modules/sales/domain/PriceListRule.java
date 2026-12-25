package com.gnurt.erp.modules.sales.domain;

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
@Table(name = "price_list_rules")
public class PriceListRule extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "price_list_id", nullable = false)
    private PriceList priceList;

    @Column(name = "product_id", nullable = false)
    private UUID productId;

    @Column(name = "min_qty", nullable = false, precision = 19, scale = 4)
    private BigDecimal minQty = BigDecimal.ONE;

    @Column(name = "unit_price", nullable = false, precision = 19, scale = 4)
    private BigDecimal unitPrice = BigDecimal.ZERO;

    @Column(name = "discount_rate", nullable = false, precision = 7, scale = 4)
    private BigDecimal discountRate = BigDecimal.ZERO;

    @Column(name = "notes")
    private String notes;

    protected PriceListRule() {
        // JPA
    }

    public PriceListRule(UUID productId, BigDecimal minQty, BigDecimal unitPrice,
                         BigDecimal discountRate, String notes) {
        this.productId = productId;
        this.minQty = (minQty == null ? BigDecimal.ONE : minQty).setScale(4, RoundingMode.HALF_UP);
        this.unitPrice = (unitPrice == null ? BigDecimal.ZERO : unitPrice).setScale(4, RoundingMode.HALF_UP);
        this.discountRate = (discountRate == null ? BigDecimal.ZERO : discountRate)
                .setScale(4, RoundingMode.HALF_UP);
        this.notes = notes;
    }

    void attachTo(PriceList priceList) {
        this.priceList = priceList;
    }

    public PriceList getPriceList() {
        return priceList;
    }

    public UUID getProductId() {
        return productId;
    }

    public BigDecimal getMinQty() {
        return minQty;
    }

    public BigDecimal getUnitPrice() {
        return unitPrice;
    }

    public BigDecimal getDiscountRate() {
        return discountRate;
    }

    public String getNotes() {
        return notes;
    }
}
