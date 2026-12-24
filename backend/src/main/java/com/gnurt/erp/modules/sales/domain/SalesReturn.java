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
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Sales Return against a confirmed Delivery Order
 * (docs/02-business-flows.md §1.2, docs/design/issue-29-delivery-invoice-return-api.md §4).
 */
@Entity
@Table(name = "sales_returns")
public class SalesReturn extends AuditableEntity {

    @Column(name = "return_no", nullable = false, unique = true, length = 64)
    private String returnNo;

    @Column(name = "do_id", nullable = false)
    private UUID doId;

    @Column(name = "customer_id", nullable = false)
    private UUID customerId;

    @Column(name = "warehouse_id", nullable = false)
    private UUID warehouseId;

    @Column(name = "return_date", nullable = false)
    private LocalDate returnDate;

    @Column(name = "reason", nullable = false)
    private String reason;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private SalesReturnStatus status = SalesReturnStatus.DRAFT;

    @Column(name = "approved_by")
    private UUID approvedBy;

    @Column(name = "approved_at")
    private Instant approvedAt;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    @OneToMany(mappedBy = "salesReturn", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<SalesReturnLine> lines = new ArrayList<>();

    protected SalesReturn() {
        // JPA
    }

    public SalesReturn(String returnNo, UUID doId, UUID customerId, UUID warehouseId,
                       LocalDate returnDate, String reason) {
        this.returnNo = returnNo;
        this.doId = doId;
        this.customerId = customerId;
        this.warehouseId = warehouseId;
        this.returnDate = returnDate;
        this.reason = reason;
        this.status = SalesReturnStatus.DRAFT;
    }

    public String getReturnNo() {
        return returnNo;
    }

    public UUID getDoId() {
        return doId;
    }

    public UUID getCustomerId() {
        return customerId;
    }

    public UUID getWarehouseId() {
        return warehouseId;
    }

    public LocalDate getReturnDate() {
        return returnDate;
    }

    public String getReason() {
        return reason;
    }

    public SalesReturnStatus getStatus() {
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

    public List<SalesReturnLine> getLines() {
        return lines;
    }

    public void update(LocalDate returnDate, String reason) {
        if (!status.canEdit()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Sales return can only be edited in DRAFT (status " + status + ")");
        }
        if (returnDate != null) {
            this.returnDate = returnDate;
        }
        if (reason != null && !reason.isBlank()) {
            this.reason = reason;
        }
    }

    public void replaceLines(List<SalesReturnLine> newLines) {
        if (!status.canEdit()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Sales return can only be edited in DRAFT (status " + status + ")");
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
                    "Cannot submit a sales return in status " + status);
        }
        if (lines.isEmpty()) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "A sales return needs at least one line");
        }
        this.status = SalesReturnStatus.PENDING_APPROVAL;
    }

    public void approve(UUID actorId) {
        if (!status.canApprove()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Cannot approve a sales return in status " + status);
        }
        this.status = SalesReturnStatus.APPROVED;
        this.approvedBy = actorId;
        this.approvedAt = Instant.now();
    }

    public void receive() {
        if (!status.canReceive()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Sales return must be APPROVED before receiving (status " + status + ")");
        }
        this.status = SalesReturnStatus.RECEIVED;
    }

    public void cancel() {
        if (!status.canCancel()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Cannot cancel a sales return in status " + status);
        }
        this.status = SalesReturnStatus.CANCELLED;
    }

    public BigDecimal totalCost() {
        return lines.stream().map(SalesReturnLine::totalCost)
                .reduce(BigDecimal.ZERO, BigDecimal::add).setScale(4, RoundingMode.HALF_UP);
    }
}
