package com.gnurt.erp.modules.purchasing.domain;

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
 * Supplier bill (AP document) with GRNI clearing
 * (docs/02-business-flows.md §1.1 & §2.7, docs/design/issue-25-grn-supplier-bill-api.md).
 */
@Entity
@Table(name = "supplier_bills")
public class SupplierBill extends AuditableEntity {

    @Column(name = "bill_no", nullable = false, unique = true, length = 64)
    private String billNo;

    @Column(name = "supplier_invoice_ref", length = 64)
    private String supplierInvoiceRef;

    @Column(name = "supplier_id", nullable = false)
    private UUID supplierId;

    @Column(name = "po_id")
    private UUID poId;

    @Column(name = "grn_id")
    private UUID grnId;

    @Column(name = "bill_date", nullable = false)
    private LocalDate billDate;

    @Column(name = "due_date", nullable = false)
    private LocalDate dueDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private BillStatus status = BillStatus.DRAFT;

    @Column(name = "subtotal", nullable = false, precision = 19, scale = 4)
    private BigDecimal subtotal = BigDecimal.ZERO;

    @Column(name = "tax_amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal taxAmount = BigDecimal.ZERO;

    @Column(name = "total_amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal totalAmount = BigDecimal.ZERO;

    @Column(name = "paid_amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal paidAmount = BigDecimal.ZERO;

    @Column(name = "journal_entry_id")
    private UUID journalEntryId;

    @Column(name = "match_status", nullable = false, length = 24)
    private String matchStatus = "UNMATCHED";

    @Column(name = "match_override_reason")
    private String matchOverrideReason;

    @Column(name = "match_override_by")
    private UUID matchOverrideBy;

    @Column(name = "match_override_at")
    private java.time.Instant matchOverrideAt;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    @OneToMany(mappedBy = "bill", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<SupplierBillLine> lines = new ArrayList<>();

    protected SupplierBill() {
        // JPA
    }

    public SupplierBill(String billNo, UUID supplierId, UUID poId, UUID grnId,
                        String supplierInvoiceRef, LocalDate billDate, LocalDate dueDate) {
        this.billNo = billNo;
        this.supplierId = supplierId;
        this.poId = poId;
        this.grnId = grnId;
        this.supplierInvoiceRef = supplierInvoiceRef;
        this.billDate = billDate;
        this.dueDate = dueDate;
        this.status = BillStatus.DRAFT;
    }

    public String getBillNo() {
        return billNo;
    }

    public String getSupplierInvoiceRef() {
        return supplierInvoiceRef;
    }

    public UUID getSupplierId() {
        return supplierId;
    }

    public UUID getPoId() {
        return poId;
    }

    public UUID getGrnId() {
        return grnId;
    }

    public LocalDate getBillDate() {
        return billDate;
    }

    public LocalDate getDueDate() {
        return dueDate;
    }

    public BillStatus getStatus() {
        return status;
    }

    public BigDecimal getSubtotal() {
        return subtotal;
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

    public String getMatchStatus() {
        return matchStatus;
    }

    public String getMatchOverrideReason() {
        return matchOverrideReason;
    }

    public UUID getMatchOverrideBy() {
        return matchOverrideBy;
    }

    public java.time.Instant getMatchOverrideAt() {
        return matchOverrideAt;
    }

    /** Records the latest 3-way match verdict (issue #101) without overriding a mismatch. */
    public void recordMatchStatus(String matchStatus) {
        this.matchStatus = matchStatus;
    }

    /** Immutable audit trail of a Director/Admin override of a mismatched bill. */
    public void recordMatchOverride(String reason, UUID actorId) {
        this.matchStatus = "OVERRIDDEN";
        this.matchOverrideReason = reason;
        this.matchOverrideBy = actorId;
        this.matchOverrideAt = java.time.Instant.now();
    }

    public List<SupplierBillLine> getLines() {
        return lines;
    }

    public void update(LocalDate billDate, LocalDate dueDate, String supplierInvoiceRef) {
        if (!status.canEdit()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Supplier bill can only be edited in DRAFT (status " + status + ")");
        }
        if (billDate != null) {
            this.billDate = billDate;
        }
        if (dueDate != null) {
            this.dueDate = dueDate;
        }
        if (supplierInvoiceRef != null) {
            this.supplierInvoiceRef = supplierInvoiceRef;
        }
    }

    public void replaceLines(List<SupplierBillLine> newLines) {
        if (!status.canEdit()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Supplier bill can only be edited in DRAFT (status " + status + ")");
        }
        lines.clear();
        newLines.forEach(line -> {
            line.attachTo(this);
            lines.add(line);
        });
        recalculateTotals();
    }

    public void recalculateTotals() {
        this.subtotal = lines.stream().map(SupplierBillLine::netAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add).setScale(4, RoundingMode.HALF_UP);
        this.taxAmount = lines.stream().map(SupplierBillLine::taxAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add).setScale(4, RoundingMode.HALF_UP);
        this.totalAmount = subtotal.add(taxAmount).setScale(4, RoundingMode.HALF_UP);
    }

    public void post(UUID journalEntryId) {
        if (!status.canPost()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Cannot post a supplier bill in status " + status);
        }
        if (lines.isEmpty()) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "A supplier bill needs at least one line");
        }
        this.status = BillStatus.POSTED;
        this.journalEntryId = journalEntryId;
    }

    public void cancel() {
        if (!status.canCancel()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Cannot cancel a supplier bill in status " + status);
        }
        this.status = BillStatus.CANCELLED;
    }

    /**
     * Applies a supplier payment allocation: PARTIALLY_PAID or PAID once paid_amount reaches
     * total_amount (used by the unified AP payment flow, issue #27).
     */
    public void applyPayment(BigDecimal amount) {
        if (status != BillStatus.POSTED && status != BillStatus.PARTIALLY_PAID) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Payments can only be allocated to POSTED bills (status " + status + ")");
        }
        BigDecimal outstanding = totalAmount.subtract(paidAmount);
        if (amount.compareTo(outstanding) > 0) {
            throw new AppException(ErrorCode.VALIDATION_ERROR,
                    "Allocation exceeds the outstanding bill balance");
        }
        this.paidAmount = paidAmount.add(amount).setScale(4, RoundingMode.HALF_UP);
        this.status = paidAmount.compareTo(totalAmount) >= 0
                ? BillStatus.PAID : BillStatus.PARTIALLY_PAID;
    }
}
