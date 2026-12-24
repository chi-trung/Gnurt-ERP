package com.gnurt.erp.modules.accounting.domain;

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
 * Unified AR receipt / AP payment with allocations (docs/design/issue-27-payments-allocation-api.md).
 */
@Entity
@Table(name = "payments")
public class Payment extends AuditableEntity {

    @Column(name = "payment_no", nullable = false, unique = true, length = 64)
    private String paymentNo;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_type", nullable = false, length = 16)
    private PaymentType paymentType;

    @Column(name = "partner_type", nullable = false, length = 16)
    private String partnerType;

    @Column(name = "partner_id", nullable = false)
    private UUID partnerId;

    @Column(name = "payment_date", nullable = false)
    private LocalDate paymentDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_method", nullable = false, length = 16)
    private PaymentMethod paymentMethod;

    @Column(name = "amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal amount;

    @Column(name = "reference_note")
    private String referenceNote;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private PaymentStatus status = PaymentStatus.DRAFT;

    @Column(name = "journal_entry_id")
    private UUID journalEntryId;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    @OneToMany(mappedBy = "payment", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<PaymentAllocation> allocations = new ArrayList<>();

    protected Payment() {
        // JPA
    }

    public Payment(String paymentNo, PaymentType paymentType, String partnerType, UUID partnerId,
                   LocalDate paymentDate, PaymentMethod paymentMethod, BigDecimal amount, String referenceNote) {
        this.paymentNo = paymentNo;
        this.paymentType = paymentType;
        this.partnerType = partnerType;
        this.partnerId = partnerId;
        this.paymentDate = paymentDate;
        this.paymentMethod = paymentMethod;
        this.amount = amount.setScale(4, RoundingMode.HALF_UP);
        this.referenceNote = referenceNote;
        this.status = PaymentStatus.DRAFT;
    }

    public String getPaymentNo() {
        return paymentNo;
    }

    public PaymentType getPaymentType() {
        return paymentType;
    }

    public String getPartnerType() {
        return partnerType;
    }

    public UUID getPartnerId() {
        return partnerId;
    }

    public LocalDate getPaymentDate() {
        return paymentDate;
    }

    public PaymentMethod getPaymentMethod() {
        return paymentMethod;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public String getReferenceNote() {
        return referenceNote;
    }

    public PaymentStatus getStatus() {
        return status;
    }

    public UUID getJournalEntryId() {
        return journalEntryId;
    }

    public long getVersion() {
        return version;
    }

    public List<PaymentAllocation> getAllocations() {
        return allocations;
    }

    public BigDecimal allocatedTotal() {
        return allocations.stream().map(PaymentAllocation::getAllocatedAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add).setScale(4, RoundingMode.HALF_UP);
    }

    public void update(LocalDate paymentDate, PaymentMethod paymentMethod, BigDecimal amount, String referenceNote) {
        if (!status.canEdit()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Payment can only be edited in DRAFT (status " + status + ")");
        }
        if (paymentDate != null) {
            this.paymentDate = paymentDate;
        }
        if (paymentMethod != null) {
            this.paymentMethod = paymentMethod;
        }
        if (amount != null) {
            this.amount = amount.setScale(4, RoundingMode.HALF_UP);
        }
        if (referenceNote != null) {
            this.referenceNote = referenceNote;
        }
    }

    public void replaceAllocations(List<PaymentAllocation> newAllocations) {
        if (!status.canEdit()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Payment can only be edited in DRAFT (status " + status + ")");
        }
        allocations.clear();
        newAllocations.forEach(allocation -> {
            allocation.attachTo(this);
            allocations.add(allocation);
        });
        validateAllocationTotal();
    }

    public void validateAllocationTotal() {
        if (allocatedTotal().compareTo(amount) > 0) {
            throw new AppException(ErrorCode.VALIDATION_ERROR,
                    "Allocated amount " + allocatedTotal().toPlainString()
                            + " exceeds the payment amount " + amount.toPlainString(),
                    List.of(new AppException.FieldIssue("allocations",
                            "Allocated total must not exceed the payment amount")));
        }
    }

    public void post(UUID journalEntryId) {
        if (!status.canPost()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Cannot post a payment in status " + status);
        }
        validateAllocationTotal();
        this.status = PaymentStatus.POSTED;
        this.journalEntryId = journalEntryId;
    }

    public void cancel() {
        if (!status.canCancel()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Cannot cancel a payment in status " + status);
        }
        this.status = PaymentStatus.CANCELLED;
    }
}
