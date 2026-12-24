package com.gnurt.erp.modules.hrm.domain;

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
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Monthly payroll run (docs/02-business-flows.md §1.4, issue #35).
 */
@Entity
@Table(name = "payroll_runs")
public class PayrollRun extends AuditableEntity {

    @Column(name = "payroll_no", nullable = false, unique = true, length = 64)
    private String payrollNo;

    @Column(name = "period_month", nullable = false, unique = true, length = 7)
    private String periodMonth;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private PayrollStatus status = PayrollStatus.DRAFT;

    @Column(name = "total_gross", nullable = false, precision = 19, scale = 4)
    private BigDecimal totalGross = BigDecimal.ZERO;

    @Column(name = "total_deduction", nullable = false, precision = 19, scale = 4)
    private BigDecimal totalDeduction = BigDecimal.ZERO;

    @Column(name = "total_net", nullable = false, precision = 19, scale = 4)
    private BigDecimal totalNet = BigDecimal.ZERO;

    @Column(name = "journal_entry_id")
    private UUID journalEntryId;

    @Column(name = "approved_by")
    private UUID approvedBy;

    @Column(name = "paid_at")
    private Instant paidAt;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    @OneToMany(mappedBy = "payrollRun", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<PayrollLine> lines = new ArrayList<>();

    protected PayrollRun() {
        // JPA
    }

    public PayrollRun(String payrollNo, String periodMonth) {
        this.payrollNo = payrollNo;
        this.periodMonth = periodMonth;
        this.status = PayrollStatus.DRAFT;
    }

    public String getPayrollNo() {
        return payrollNo;
    }

    public String getPeriodMonth() {
        return periodMonth;
    }

    public PayrollStatus getStatus() {
        return status;
    }

    public BigDecimal getTotalGross() {
        return totalGross;
    }

    public BigDecimal getTotalDeduction() {
        return totalDeduction;
    }

    public BigDecimal getTotalNet() {
        return totalNet;
    }

    public UUID getJournalEntryId() {
        return journalEntryId;
    }

    public UUID getApprovedBy() {
        return approvedBy;
    }

    public Instant getPaidAt() {
        return paidAt;
    }

    public long getVersion() {
        return version;
    }

    public List<PayrollLine> getLines() {
        return lines;
    }

    public void replaceLines(List<PayrollLine> newLines) {
        lines.clear();
        newLines.forEach(line -> {
            line.attachTo(this);
            lines.add(line);
        });
        recalculateTotals();
    }

    public void recalculateTotals() {
        this.totalGross = lines.stream().map(PayrollLine::grossSalary)
                .reduce(BigDecimal.ZERO, BigDecimal::add).setScale(4, RoundingMode.HALF_UP);
        this.totalDeduction = lines.stream().map(PayrollLine::getDeductionAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add).setScale(4, RoundingMode.HALF_UP);
        this.totalNet = lines.stream().map(PayrollLine::getNetSalary)
                .reduce(BigDecimal.ZERO, BigDecimal::add).setScale(4, RoundingMode.HALF_UP);
    }

    public void approve(UUID actorId) {
        if (!status.canApprove()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Cannot approve a payroll run in status " + status);
        }
        if (lines.isEmpty()) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "A payroll run needs at least one employee line");
        }
        this.status = PayrollStatus.APPROVED;
        this.approvedBy = actorId;
    }

    public void markPosted(UUID journalEntryId) {
        if (!status.canPost()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Payroll run must be APPROVED before posting (status " + status + ")");
        }
        this.status = PayrollStatus.POSTED;
        this.journalEntryId = journalEntryId;
    }

    public void markPaid() {
        if (!status.canPay()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Payroll run must be POSTED before paying (status " + status + ")");
        }
        this.status = PayrollStatus.PAID;
        this.paidAt = Instant.now();
    }
}
