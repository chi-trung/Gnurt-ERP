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
 * Sales Invoice (AR document) — docs/02-business-flows.md §1.2 & §2.7.
 */
@Entity
@Table(name = "sales_invoices")
public class SalesInvoice extends AuditableEntity {

    @Column(name = "invoice_no", nullable = false, unique = true, length = 64)
    private String invoiceNo;

    @Column(name = "customer_id", nullable = false)
    private UUID customerId;

    @Column(name = "so_id")
    private UUID soId;

    @Column(name = "do_id")
    private UUID doId;

    @Column(name = "invoice_date", nullable = false)
    private LocalDate invoiceDate;

    @Column(name = "due_date", nullable = false)
    private LocalDate dueDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private SalesInvoiceStatus status = SalesInvoiceStatus.DRAFT;

    @Column(name = "subtotal", nullable = false, precision = 19, scale = 4)
    private BigDecimal subtotal = BigDecimal.ZERO;

    @Column(name = "discount_amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal discountAmount = BigDecimal.ZERO;

    @Column(name = "tax_amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal taxAmount = BigDecimal.ZERO;

    @Column(name = "total_amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal totalAmount = BigDecimal.ZERO;

    @Column(name = "paid_amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal paidAmount = BigDecimal.ZERO;

    @Column(name = "journal_entry_id")
    private UUID journalEntryId;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    @OneToMany(mappedBy = "invoice", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<SalesInvoiceLine> lines = new ArrayList<>();

    protected SalesInvoice() {
        // JPA
    }

    public SalesInvoice(String invoiceNo, UUID customerId, UUID soId, UUID doId,
                        LocalDate invoiceDate, LocalDate dueDate) {
        this.invoiceNo = invoiceNo;
        this.customerId = customerId;
        this.soId = soId;
        this.doId = doId;
        this.invoiceDate = invoiceDate;
        this.dueDate = dueDate;
        this.status = SalesInvoiceStatus.DRAFT;
    }

    public String getInvoiceNo() {
        return invoiceNo;
    }

    public UUID getCustomerId() {
        return customerId;
    }

    public UUID getSoId() {
        return soId;
    }

    public UUID getDoId() {
        return doId;
    }

    public LocalDate getInvoiceDate() {
        return invoiceDate;
    }

    public LocalDate getDueDate() {
        return dueDate;
    }

    public SalesInvoiceStatus getStatus() {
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

    public BigDecimal getPaidAmount() {
        return paidAmount;
    }

    public UUID getJournalEntryId() {
        return journalEntryId;
    }

    public long getVersion() {
        return version;
    }

    public List<SalesInvoiceLine> getLines() {
        return lines;
    }

    public void update(LocalDate invoiceDate, LocalDate dueDate) {
        if (!status.canEdit()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Sales invoice can only be edited in DRAFT (status " + status + ")");
        }
        if (invoiceDate != null) {
            this.invoiceDate = invoiceDate;
        }
        if (dueDate != null) {
            this.dueDate = dueDate;
        }
    }

    public void replaceLines(List<SalesInvoiceLine> newLines) {
        if (!status.canEdit()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Sales invoice can only be edited in DRAFT (status " + status + ")");
        }
        lines.clear();
        newLines.forEach(line -> {
            line.attachTo(this);
            lines.add(line);
        });
        recalculateTotals();
    }

    public void recalculateTotals() {
        this.subtotal = lines.stream().map(SalesInvoiceLine::netAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add).setScale(4, RoundingMode.HALF_UP);
        this.discountAmount = lines.stream().map(SalesInvoiceLine::discountAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add).setScale(4, RoundingMode.HALF_UP);
        this.taxAmount = lines.stream().map(SalesInvoiceLine::taxAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add).setScale(4, RoundingMode.HALF_UP);
        this.totalAmount = subtotal.add(taxAmount).setScale(4, RoundingMode.HALF_UP);
    }

    public void post(UUID journalEntryId) {
        if (!status.canPost()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Cannot post a sales invoice in status " + status);
        }
        if (lines.isEmpty()) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "A sales invoice needs at least one line");
        }
        this.status = SalesInvoiceStatus.POSTED;
        this.journalEntryId = journalEntryId;
    }

    public void cancel() {
        if (!status.canCancel()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Cannot cancel a sales invoice in status " + status);
        }
        this.status = SalesInvoiceStatus.CANCELLED;
    }

    /**
     * Applies a customer receipt allocation: PARTIALLY_PAID or PAID once paid_amount reaches
     * total_amount (used by the unified AR payment flow, issue #27).
     */
    public void applyPayment(BigDecimal amount) {
        if (status != SalesInvoiceStatus.POSTED && status != SalesInvoiceStatus.PARTIALLY_PAID) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Payments can only be allocated to POSTED invoices (status " + status + ")");
        }
        BigDecimal outstanding = totalAmount.subtract(paidAmount);
        if (amount.compareTo(outstanding) > 0) {
            throw new AppException(ErrorCode.VALIDATION_ERROR,
                    "Allocation exceeds the outstanding invoice balance");
        }
        this.paidAmount = paidAmount.add(amount).setScale(4, RoundingMode.HALF_UP);
        this.status = paidAmount.compareTo(totalAmount) >= 0
                ? SalesInvoiceStatus.PAID : SalesInvoiceStatus.PARTIALLY_PAID;
    }
}
