package com.gnurt.erp.modules.purchasing.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.FetchType;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.UUID;

@Entity
@Table(name = "supplier_bill_lines")
public class SupplierBillLine {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "bill_id", nullable = false)
    private SupplierBill bill;

    @Column(name = "product_id")
    private UUID productId;

    @Column(name = "description", nullable = false)
    private String description;

    @Column(name = "qty", nullable = false, precision = 19, scale = 4)
    private BigDecimal qty;

    @Column(name = "unit_price", nullable = false, precision = 19, scale = 4)
    private BigDecimal unitPrice = BigDecimal.ZERO;

    @Column(name = "tax_rate", nullable = false, precision = 7, scale = 4)
    private BigDecimal taxRate = BigDecimal.ZERO;

    @Column(name = "line_total", nullable = false, precision = 19, scale = 4)
    private BigDecimal lineTotal = BigDecimal.ZERO;

    protected SupplierBillLine() {
        // JPA
    }

    public SupplierBillLine(UUID productId, String description, BigDecimal qty, BigDecimal unitPrice,
                            BigDecimal taxRate) {
        this.productId = productId;
        this.description = description;
        this.qty = qty.setScale(4, RoundingMode.HALF_UP);
        this.unitPrice = (unitPrice == null ? BigDecimal.ZERO : unitPrice).setScale(4, RoundingMode.HALF_UP);
        this.taxRate = (taxRate == null ? BigDecimal.ZERO : taxRate).setScale(4, RoundingMode.HALF_UP);
        recalculate();
    }

    @PrePersist
    protected void onCreate() {
        if (id == null) {
            id = UUID.randomUUID();
        }
    }

    void attachTo(SupplierBill bill) {
        this.bill = bill;
    }

    public void recalculate() {
        this.lineTotal = netAmount().add(taxAmount()).setScale(4, RoundingMode.HALF_UP);
    }

    public BigDecimal netAmount() {
        return qty.multiply(unitPrice).setScale(4, RoundingMode.HALF_UP);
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

    public String getDescription() {
        return description;
    }

    public BigDecimal getQty() {
        return qty;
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
