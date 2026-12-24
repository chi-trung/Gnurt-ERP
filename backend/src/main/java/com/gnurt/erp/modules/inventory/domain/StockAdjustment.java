package com.gnurt.erp.modules.inventory.domain;

import com.gnurt.erp.shared.domain.AuditableEntity;
import com.gnurt.erp.shared.exception.AppException;
import com.gnurt.erp.shared.exception.ErrorCode;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Stock count adjustment with approval workflow (docs/02-business-flows.md §2.8, issue #24).
 * A non-empty reason is mandatory at creation and when rejecting.
 */
@Entity
@Table(name = "stock_adjustments")
public class StockAdjustment extends AuditableEntity {

    @Column(name = "adjustment_no", nullable = false, unique = true, length = 64)
    private String adjustmentNo;

    @Column(name = "warehouse_id", nullable = false)
    private UUID warehouseId;

    @Column(name = "adjustment_date", nullable = false)
    private LocalDate adjustmentDate;

    @Column(name = "reason", nullable = false)
    private String reason;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private AdjustmentStatus status = AdjustmentStatus.DRAFT;

    @Column(name = "approved_by")
    private UUID approvedBy;

    @Column(name = "approved_at")
    private Instant approvedAt;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    @OneToMany(mappedBy = "adjustment", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("productId ASC")
    private List<StockAdjustmentLine> lines = new ArrayList<>();

    protected StockAdjustment() {
        // JPA
    }

    public StockAdjustment(String adjustmentNo, UUID warehouseId, LocalDate adjustmentDate, String reason) {
        this.adjustmentNo = adjustmentNo;
        this.warehouseId = warehouseId;
        this.adjustmentDate = adjustmentDate;
        this.reason = reason;
        this.status = AdjustmentStatus.DRAFT;
    }

    public String getAdjustmentNo() {
        return adjustmentNo;
    }

    public UUID getWarehouseId() {
        return warehouseId;
    }

    public LocalDate getAdjustmentDate() {
        return adjustmentDate;
    }

    public String getReason() {
        return reason;
    }

    public AdjustmentStatus getStatus() {
        return status;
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

    public List<StockAdjustmentLine> getLines() {
        return lines;
    }

    public void update(UUID warehouseId, LocalDate adjustmentDate, String reason) {
        if (warehouseId != null) {
            this.warehouseId = warehouseId;
        }
        if (adjustmentDate != null) {
            this.adjustmentDate = adjustmentDate;
        }
        if (reason != null && !reason.isBlank()) {
            this.reason = reason;
        }
    }

    public void replaceLines(List<StockAdjustmentLine> newLines) {
        lines.clear();
        newLines.forEach(line -> {
            line.attachTo(this);
            lines.add(line);
        });
    }

    public void submit() {
        if (!status.canSubmit()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Cannot submit a stock adjustment in status " + status);
        }
        this.status = AdjustmentStatus.PENDING_APPROVAL;
    }

    public void approve(UUID approverId) {
        if (!status.canApprove()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Cannot approve a stock adjustment in status " + status);
        }
        this.status = AdjustmentStatus.APPROVED;
        this.approvedBy = approverId;
        this.approvedAt = Instant.now();
    }

    public void reject(String rejectReason) {
        if (!status.canReject()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Cannot reject a stock adjustment in status " + status);
        }
        if (rejectReason == null || rejectReason.isBlank()) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "A rejection reason is required",
                    List.of(new AppException.FieldIssue("reason", "Rejection reason must not be blank")));
        }
        this.status = AdjustmentStatus.REJECTED;
        this.reason = this.reason + " | Rejected: " + rejectReason.trim();
    }

    public void cancel() {
        if (!status.canCancel()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Cannot cancel a stock adjustment in status " + status);
        }
        this.status = AdjustmentStatus.CANCELLED;
    }
}
