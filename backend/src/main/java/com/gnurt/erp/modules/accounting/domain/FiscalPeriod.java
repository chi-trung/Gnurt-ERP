package com.gnurt.erp.modules.accounting.domain;

import com.gnurt.erp.shared.domain.AuditableEntity;
import com.gnurt.erp.shared.exception.AppException;
import com.gnurt.erp.shared.exception.ErrorCode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Accounting period; posting into a CLOSED period is rejected with FISCAL_PERIOD_CLOSED.
 */
@Entity
@Table(name = "fiscal_periods")
public class FiscalPeriod extends AuditableEntity {

    @Column(name = "code", nullable = false, unique = true, length = 16)
    private String code;

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @Column(name = "end_date", nullable = false)
    private LocalDate endDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 8)
    private FiscalPeriodStatus status = FiscalPeriodStatus.OPEN;

    @Column(name = "closed_by")
    private UUID closedBy;

    @Column(name = "closed_at")
    private Instant closedAt;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected FiscalPeriod() {
        // JPA
    }

    public FiscalPeriod(String code, LocalDate startDate, LocalDate endDate) {
        this.code = code;
        this.startDate = startDate;
        this.endDate = endDate;
        this.status = FiscalPeriodStatus.OPEN;
    }

    public String getCode() {
        return code;
    }

    public LocalDate getStartDate() {
        return startDate;
    }

    public LocalDate getEndDate() {
        return endDate;
    }

    public FiscalPeriodStatus getStatus() {
        return status;
    }

    public UUID getClosedBy() {
        return closedBy;
    }

    public Instant getClosedAt() {
        return closedAt;
    }

    public long getVersion() {
        return version;
    }

    public boolean covers(LocalDate date) {
        return date != null && !date.isBefore(startDate) && !date.isAfter(endDate);
    }

    public boolean isClosed() {
        return status == FiscalPeriodStatus.CLOSED;
    }

    public void close(UUID actorId) {
        if (isClosed()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION, "Fiscal period already closed: " + code);
        }
        this.status = FiscalPeriodStatus.CLOSED;
        this.closedBy = actorId;
        this.closedAt = Instant.now();
    }

    public void reopen() {
        if (!isClosed()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION, "Fiscal period is already open: " + code);
        }
        this.status = FiscalPeriodStatus.OPEN;
        this.closedBy = null;
        this.closedAt = null;
    }
}
