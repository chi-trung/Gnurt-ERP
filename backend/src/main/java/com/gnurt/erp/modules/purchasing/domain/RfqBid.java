package com.gnurt.erp.modules.purchasing.domain;

import com.gnurt.erp.shared.domain.AuditableEntity;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "rfq_bids")
public class RfqBid extends AuditableEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "rfq_id", nullable = false)
    private Rfq rfq;

    @Column(name = "supplier_id", nullable = false)
    private UUID supplierId;

    @Column(name = "currency", nullable = false, length = 8)
    private String currency = "VND";

    @Column(name = "lead_time_days", nullable = false)
    private int leadTimeDays;

    @Column(name = "payment_terms", length = 128)
    private String paymentTerms;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private RfqBidStatus status = RfqBidStatus.SUBMITTED;

    @Column(name = "total_amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal totalAmount = BigDecimal.ZERO;

    @Column(name = "score", precision = 7, scale = 4)
    private BigDecimal score;

    @Column(name = "notes")
    private String notes;

    @OneToMany(mappedBy = "bid", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<RfqBidLine> lines = new ArrayList<>();

    protected RfqBid() {
        // JPA
    }

    public RfqBid(UUID supplierId, String currency, int leadTimeDays, String paymentTerms, String notes) {
        this.supplierId = supplierId;
        this.currency = currency == null || currency.isBlank() ? "VND" : currency;
        this.leadTimeDays = leadTimeDays;
        this.paymentTerms = paymentTerms;
        this.notes = notes;
        this.status = RfqBidStatus.SUBMITTED;
    }

    void attachTo(Rfq rfq) {
        this.rfq = rfq;
    }

    public void replaceLines(List<RfqBidLine> newLines) {
        lines.clear();
        for (RfqBidLine line : newLines) {
            line.attachTo(this);
            lines.add(line);
        }
        recalculateTotal();
    }

    public void updateTerms(String currency, int leadTimeDays, String paymentTerms, String notes) {
        this.currency = currency == null || currency.isBlank() ? "VND" : currency;
        this.leadTimeDays = leadTimeDays;
        this.paymentTerms = paymentTerms;
        this.notes = notes;
    }

    public void recalculateTotal() {
        this.totalAmount = lines.stream().map(RfqBidLine::getLineTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add).setScale(4, RoundingMode.HALF_UP);
    }

    public UUID getSupplierId() {
        return supplierId;
    }

    public String getCurrency() {
        return currency;
    }

    public int getLeadTimeDays() {
        return leadTimeDays;
    }

    public String getPaymentTerms() {
        return paymentTerms;
    }

    public RfqBidStatus getStatus() {
        return status;
    }

    public BigDecimal getTotalAmount() {
        return totalAmount;
    }

    public BigDecimal getScore() {
        return score;
    }

    public String getNotes() {
        return notes;
    }

    public List<RfqBidLine> getLines() {
        return lines;
    }

    public void setScore(BigDecimal score) {
        this.score = score == null ? null : score.setScale(4, RoundingMode.HALF_UP);
    }

    public void markAwarded() {
        this.status = RfqBidStatus.AWARDED;
    }

    public void markRejected() {
        if (status == RfqBidStatus.SUBMITTED) {
            this.status = RfqBidStatus.REJECTED;
        }
    }
}
