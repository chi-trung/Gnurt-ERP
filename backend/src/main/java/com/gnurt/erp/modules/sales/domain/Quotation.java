package com.gnurt.erp.modules.sales.domain;

import com.gnurt.erp.shared.domain.AuditableEntity;
import com.gnurt.erp.shared.exception.AppException;
import com.gnurt.erp.shared.exception.ErrorCode;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Sales Quotation (docs/02-business-flows.md §2.4).
 */
@Entity
@Table(name = "quotations")
public class Quotation extends AuditableEntity {

    @Column(name = "qt_no", nullable = false, unique = true, length = 64)
    private String qtNo;

    @Column(name = "customer_id", nullable = false)
    private UUID customerId;

    @Column(name = "salesperson_id")
    private UUID salespersonId;

    @Column(name = "quote_date", nullable = false)
    private LocalDate quoteDate;

    @Column(name = "valid_until")
    private LocalDate validUntil;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private QuotationStatus status = QuotationStatus.DRAFT;

    @Column(name = "subtotal", nullable = false, precision = 19, scale = 4)
    private BigDecimal subtotal = BigDecimal.ZERO;

    @Column(name = "discount_amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal discountAmount = BigDecimal.ZERO;

    @Column(name = "tax_amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal taxAmount = BigDecimal.ZERO;

    @Column(name = "total_amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal totalAmount = BigDecimal.ZERO;

    @Column(name = "notes")
    private String notes;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    @OneToMany(mappedBy = "quotation", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<QuotationLine> lines = new ArrayList<>();

    protected Quotation() {
        // JPA
    }

    public Quotation(String qtNo, UUID customerId, UUID salespersonId, LocalDate quoteDate,
                     LocalDate validUntil, String notes) {
        this.qtNo = qtNo;
        this.customerId = customerId;
        this.salespersonId = salespersonId;
        this.quoteDate = quoteDate;
        this.validUntil = validUntil;
        this.notes = notes;
        this.status = QuotationStatus.DRAFT;
    }

    public String getQtNo() {
        return qtNo;
    }

    public UUID getCustomerId() {
        return customerId;
    }

    public UUID getSalespersonId() {
        return salespersonId;
    }

    public LocalDate getQuoteDate() {
        return quoteDate;
    }

    public LocalDate getValidUntil() {
        return validUntil;
    }

    public QuotationStatus getStatus() {
        return status;
    }

    public BigDecimal getSubtotal() {
        return subtotal;
    }

    public BigDecimal getDiscountAmount() {
        return discountAmount;
    }

    public BigDecimal getTaxAmount() {
        return taxAmount;
    }

    public BigDecimal getTotalAmount() {
        return totalAmount;
    }

    public String getNotes() {
        return notes;
    }

    public long getVersion() {
        return version;
    }

    public List<QuotationLine> getLines() {
        return lines;
    }

    public void update(UUID customerId, LocalDate validUntil, String notes) {
        if (!status.canEdit()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Quotation can only be edited in DRAFT (status " + status + ")");
        }
        if (customerId != null) {
            this.customerId = customerId;
        }
        if (validUntil != null) {
            this.validUntil = validUntil;
        }
        if (notes != null) {
            this.notes = notes;
        }
    }

    public void replaceLines(List<QuotationLine> newLines) {
        if (!status.canEdit()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Quotation can only be edited in DRAFT (status " + status + ")");
        }
        lines.clear();
        newLines.forEach(line -> {
            line.attachTo(this);
            lines.add(line);
        });
        recalculateTotals();
    }

    public void recalculateTotals() {
        this.subtotal = lines.stream().map(QuotationLine::netAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add).setScale(4, RoundingMode.HALF_UP);
        this.discountAmount = lines.stream().map(QuotationLine::discountAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add).setScale(4, RoundingMode.HALF_UP);
        this.taxAmount = lines.stream().map(QuotationLine::taxAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add).setScale(4, RoundingMode.HALF_UP);
        this.totalAmount = subtotal.add(taxAmount).setScale(4, RoundingMode.HALF_UP);
    }

    public void send() {
        if (!status.canSend()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Cannot send a quotation in status " + status);
        }
        if (lines.isEmpty()) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "A quotation needs at least one line");
        }
        this.status = QuotationStatus.SENT;
    }

    public void accept() {
        if (!status.canAccept()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Only SENT quotations can be accepted (status " + status + ")");
        }
        this.status = QuotationStatus.ACCEPTED;
    }

    public void reject() {
        if (!status.canReject()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Only SENT quotations can be rejected (status " + status + ")");
        }
        this.status = QuotationStatus.REJECTED;
    }

    public void markConvertedToSo() {
        if (!status.canConvert()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Only ACCEPTED quotations can be converted to a sales order (status " + status + ")");
        }
        this.status = QuotationStatus.CONVERTED_TO_SO;
    }

    public void cancel() {
        if (!status.canCancel()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Cannot cancel a quotation in status " + status);
        }
        this.status = QuotationStatus.CANCELLED;
    }
}
