package com.gnurt.erp.modules.hrm.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.UUID;

@Entity
@Table(name = "payroll_lines")
public class PayrollLine {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "payroll_run_id", nullable = false)
    private PayrollRun payrollRun;

    @Column(name = "employee_id", nullable = false)
    private UUID employeeId;

    @Column(name = "base_salary", nullable = false, precision = 19, scale = 4)
    private BigDecimal baseSalary = BigDecimal.ZERO;

    @Column(name = "working_days", nullable = false, precision = 5, scale = 2)
    private BigDecimal workingDays = BigDecimal.ZERO;

    @Column(name = "unpaid_leave_days", nullable = false, precision = 5, scale = 2)
    private BigDecimal unpaidLeaveDays = BigDecimal.ZERO;

    @Column(name = "allowance_amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal allowanceAmount = BigDecimal.ZERO;

    @Column(name = "deduction_amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal deductionAmount = BigDecimal.ZERO;

    @Column(name = "net_salary", nullable = false, precision = 19, scale = 4)
    private BigDecimal netSalary = BigDecimal.ZERO;

    protected PayrollLine() {
        // JPA
    }

    public PayrollLine(UUID employeeId, BigDecimal baseSalary, BigDecimal workingDays,
                       BigDecimal unpaidLeaveDays, BigDecimal allowanceAmount,
                       BigDecimal deductionAmount, BigDecimal netSalary) {
        this.employeeId = employeeId;
        this.baseSalary = money(baseSalary);
        this.workingDays = scale2(workingDays);
        this.unpaidLeaveDays = scale2(unpaidLeaveDays);
        this.allowanceAmount = money(allowanceAmount);
        this.deductionAmount = money(deductionAmount);
        this.netSalary = money(netSalary);
    }

    @PrePersist
    protected void onCreate() {
        if (id == null) {
            id = UUID.randomUUID();
        }
    }

    void attachTo(PayrollRun payrollRun) {
        this.payrollRun = payrollRun;
    }

    public UUID getId() {
        return id;
    }

    public UUID getEmployeeId() {
        return employeeId;
    }

    public BigDecimal getBaseSalary() {
        return baseSalary;
    }

    public BigDecimal getWorkingDays() {
        return workingDays;
    }

    public BigDecimal getUnpaidLeaveDays() {
        return unpaidLeaveDays;
    }

    public BigDecimal getAllowanceAmount() {
        return allowanceAmount;
    }

    public BigDecimal getDeductionAmount() {
        return deductionAmount;
    }

    public BigDecimal getNetSalary() {
        return netSalary;
    }

    /** Gross salary = base − unpaid leave deduction + allowance. */
    public BigDecimal grossSalary() {
        BigDecimal dailyRate = baseSalary.divide(workingDays.signum() == 0 ? BigDecimal.ONE : workingDays,
                4, RoundingMode.HALF_UP);
        BigDecimal unpaidDeduction = dailyRate.multiply(unpaidLeaveDays).setScale(4, RoundingMode.HALF_UP);
        return baseSalary.subtract(unpaidDeduction).add(allowanceAmount).setScale(4, RoundingMode.HALF_UP);
    }

    private static BigDecimal money(BigDecimal value) {
        return (value == null ? BigDecimal.ZERO : value).setScale(4, RoundingMode.HALF_UP);
    }

    private static BigDecimal scale2(BigDecimal value) {
        return (value == null ? BigDecimal.ZERO : value).setScale(2, RoundingMode.HALF_UP);
    }
}
