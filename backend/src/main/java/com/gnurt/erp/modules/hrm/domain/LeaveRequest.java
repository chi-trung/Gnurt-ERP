package com.gnurt.erp.modules.hrm.domain;

import com.gnurt.erp.shared.domain.AuditableEntity;
import com.gnurt.erp.shared.exception.AppException;
import com.gnurt.erp.shared.exception.ErrorCode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

/**
 * Employee leave request with approval workflow (docs/02-business-flows.md §1.4).
 */
@Entity
@Table(name = "leave_requests")
public class LeaveRequest extends AuditableEntity {

    @Column(name = "employee_id", nullable = false)
    private UUID employeeId;

    @Enumerated(EnumType.STRING)
    @Column(name = "leave_type", nullable = false, length = 16)
    private LeaveType leaveType;

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @Column(name = "end_date", nullable = false)
    private LocalDate endDate;

    @Column(name = "total_days", nullable = false, precision = 5, scale = 2)
    private BigDecimal totalDays = BigDecimal.ZERO;

    @Column(name = "reason")
    private String reason;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private LeaveStatus status = LeaveStatus.PENDING;

    @Column(name = "approved_by")
    private UUID approvedBy;

    @Column(name = "approved_at")
    private Instant approvedAt;

    protected LeaveRequest() {
        // JPA
    }

    public LeaveRequest(UUID employeeId, LeaveType leaveType, LocalDate startDate, LocalDate endDate,
                        String reason) {
        if (endDate.isBefore(startDate)) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "End date must be on or after the start date",
                    java.util.List.of(new AppException.FieldIssue("endDate", "End date must be >= start date")));
        }
        this.employeeId = employeeId;
        this.leaveType = leaveType;
        this.startDate = startDate;
        this.endDate = endDate;
        this.totalDays = BigDecimal.valueOf(ChronoUnit.DAYS.between(startDate, endDate) + 1)
                .setScale(2, RoundingMode.HALF_UP);
        this.reason = reason;
        this.status = LeaveStatus.PENDING;
    }

    public UUID getEmployeeId() {
        return employeeId;
    }

    public LeaveType getLeaveType() {
        return leaveType;
    }

    public LocalDate getStartDate() {
        return startDate;
    }

    public LocalDate getEndDate() {
        return endDate;
    }

    public BigDecimal getTotalDays() {
        return totalDays;
    }

    public String getReason() {
        return reason;
    }

    public LeaveStatus getStatus() {
        return status;
    }

    public UUID getApprovedBy() {
        return approvedBy;
    }

    public Instant getApprovedAt() {
        return approvedAt;
    }

    public void approve(UUID actorId) {
        if (!status.canDecide()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Leave request already decided (status " + status + ")");
        }
        this.status = LeaveStatus.APPROVED;
        this.approvedBy = actorId;
        this.approvedAt = Instant.now();
    }

    public void reject(UUID actorId, String rejectReason) {
        if (!status.canDecide()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Leave request already decided (status " + status + ")");
        }
        if (rejectReason == null || rejectReason.isBlank()) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "A rejection reason is required",
                    java.util.List.of(new AppException.FieldIssue("reason", "Reason must not be blank")));
        }
        this.status = LeaveStatus.REJECTED;
        this.approvedBy = actorId;
        this.approvedAt = Instant.now();
        this.reason = (this.reason == null ? "" : this.reason + " | ") + "Rejected: " + rejectReason.trim();
    }

    public void cancel() {
        if (!status.canCancel()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Only PENDING leave requests can be cancelled (status " + status + ")");
        }
        this.status = LeaveStatus.CANCELLED;
    }

    public boolean covers(LocalDate date) {
        return !date.isBefore(startDate) && !date.isAfter(endDate);
    }
}
