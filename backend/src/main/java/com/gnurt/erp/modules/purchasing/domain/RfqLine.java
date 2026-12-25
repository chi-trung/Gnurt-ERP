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
@Table(name = "rfq_lines")
public class RfqLine extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "rfq_id", nullable = false)
    private Rfq rfq;

    @Column(name = "product_id", nullable = false)
    private UUID productId;

    @Column(name = "qty", nullable = false, precision = 19, scale = 4)
    private BigDecimal qty;

    @Column(name = "uom_code", length = 32)
    private String uomCode;

    @Column(name = "notes")
    private String notes;

    protected RfqLine() {
        // JPA
    }

    public RfqLine(UUID productId, BigDecimal qty, String uomCode, String notes) {
        this.productId = productId;
        this.qty = qty.setScale(4, RoundingMode.HALF_UP);
        this.uomCode = uomCode;
        this.notes = notes;
    }

    void attachTo(Rfq rfq) {
        this.rfq = rfq;
    }

    public UUID getProductId() {
        return productId;
    }

    public BigDecimal getQty() {
        return qty;
    }

    public String getUomCode() {
        return uomCode;
    }

    public String getNotes() {
        return notes;
    }
}
