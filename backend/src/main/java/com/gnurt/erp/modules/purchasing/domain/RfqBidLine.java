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
@Table(name = "rfq_bid_lines")
public class RfqBidLine extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "bid_id", nullable = false)
    private RfqBid bid;

    @Column(name = "rfq_line_id", nullable = false)
    private UUID rfqLineId;

    @Column(name = "unit_price", nullable = false, precision = 19, scale = 4)
    private BigDecimal unitPrice = BigDecimal.ZERO;

    @Column(name = "tax_rate", nullable = false, precision = 7, scale = 4)
    private BigDecimal taxRate = BigDecimal.ZERO;

    @Column(name = "line_total", nullable = false, precision = 19, scale = 4)
    private BigDecimal lineTotal = BigDecimal.ZERO;

    protected RfqBidLine() {
        // JPA
    }

    public RfqBidLine(UUID rfqLineId, BigDecimal unitPrice, BigDecimal taxRate, BigDecimal qty) {
        this.rfqLineId = rfqLineId;
        this.unitPrice = (unitPrice == null ? BigDecimal.ZERO : unitPrice).setScale(4, RoundingMode.HALF_UP);
        this.taxRate = (taxRate == null ? BigDecimal.ZERO : taxRate).setScale(4, RoundingMode.HALF_UP);
        BigDecimal net = qty.multiply(this.unitPrice);
        BigDecimal tax = net.multiply(this.taxRate).divide(new BigDecimal("100"), 8, RoundingMode.HALF_UP);
        this.lineTotal = net.add(tax).setScale(4, RoundingMode.HALF_UP);
    }

    void attachTo(RfqBid bid) {
        this.bid = bid;
    }

    public UUID getRfqLineId() {
        return rfqLineId;
    }

    public BigDecimal getUnitPrice() {
        return unitPrice;
    }

    public BigDecimal getTaxRate() {
        return taxRate;
    }

    public BigDecimal getLineTotal() {
        return lineTotal;
    }
}
