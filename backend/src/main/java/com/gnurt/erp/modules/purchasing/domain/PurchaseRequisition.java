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
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "purchase_requisitions")
public class PurchaseRequisition extends AuditableEntity {

    @Column(name = "pr_no", nullable = false, unique = true, length = 64)
    private String prNo;

    @Column(name = "branch_id")
    private UUID branchId;

    @Column(name = "requester_id")
    private UUID requesterId;

    @Column(name = "request_date", nullable = false)
    private LocalDate requestDate;

    @Column(name = "needed_date")
    private LocalDate neededDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private PrStatus status = PrStatus.DRAFT;

    @Column(name = "notes")
    private String notes;

    @Column(name = "approved_by")
    private UUID approvedBy;

    @Column(name = "approved_at")
    private Instant approvedAt;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    @OneToMany(mappedBy = "requisition", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<PurchaseRequisitionLine> lines = new ArrayList<>();

    protected PurchaseRequisition() {
        // JPA
    }

    public PurchaseRequisition(String prNo, UUID branchId, UUID requesterId, LocalDate requestDate,
                               LocalDate neededDate, String notes) {
        this.prNo = prNo;
        this.branchId = branchId;
        this.requesterId = requesterId;
        this.requestDate = requestDate;
        this.neededDate = neededDate;
        this.notes = notes;
        this.status = PrStatus.DRAFT;
    }

    public String getPrNo() {
        return prNo;
    }

    public UUID getBranchId() {
        return branchId;
    }

    public UUID getRequesterId() {
        return requesterId;
    }

    public LocalDate getRequestDate() {
        return requestDate;
    }

    public LocalDate getNeededDate() {
        return neededDate;
    }

    public PrStatus getStatus() {
        return status;
    }

    public String getNotes() {
        return notes;
    }

    public UUID getApprovedBy() {
        return approvedBy;
    }

    public Instant getApprovedAt() {
        return approvedAt;
    }

    public long getVersion() {
        return version;
    }

    public List<PurchaseRequisitionLine> getLines() {
        return lines;
    }

    public BigDecimal totalEstimatedAmount() {
        return lines.stream()
                .map(line -> line.getQty().multiply(line.getEstimatedPrice()))
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(4, RoundingMode.HALF_UP);
    }

    public void update(UUID branchId, LocalDate neededDate, String notes) {
        if (!status.canEdit()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Cannot edit a purchase requisition in status " + status);
        }
        if (branchId != null) {
            this.branchId = branchId;
        }
        if (neededDate != null) {
            this.neededDate = neededDate;
        }
        if (notes != null) {
            this.notes = notes;
        }
    }

    public void replaceLines(List<PurchaseRequisitionLine> newLines) {
        if (!status.canEdit()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Cannot edit a purchase requisition in status " + status);
        }
        lines.clear();
        newLines.forEach(line -> {
            line.attachTo(this);
            lines.add(line);
        });
    }

    public void submit() {
        if (!status.canSubmit()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Cannot submit a purchase requisition in status " + status);
        }
        this.status = PrStatus.PENDING_APPROVAL;
    }

    public void approve(UUID actorId) {
        if (!status.canApprove()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Cannot approve a purchase requisition in status " + status);
        }
        this.status = PrStatus.APPROVED;
        this.approvedBy = actorId;
        this.approvedAt = Instant.now();
    }

    public void reject(UUID actorId, String reason) {
        if (!status.canApprove()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Cannot reject a purchase requisition in status " + status);
        }
        requireReason(reason);
        this.status = PrStatus.REJECTED;
        this.approvedBy = actorId;
        this.approvedAt = Instant.now();
    }

    public void markConvertedToPo() {
        if (!status.canConvert()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Only APPROVED requisitions can be converted to a purchase order (status " + status + ")");
        }
        this.status = PrStatus.CONVERTED_TO_PO;
    }

    public void cancel() {
        if (!status.canCancel()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Cannot cancel a purchase requisition in status " + status);
        }
        this.status = PrStatus.CANCELLED;
    }

    private void requireReason(String reason) {
        if (reason == null || reason.isBlank()) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "A reason is required",
                    List.of(new AppException.FieldIssue("reason", "Reason must not be blank")));
        }
    }
}
