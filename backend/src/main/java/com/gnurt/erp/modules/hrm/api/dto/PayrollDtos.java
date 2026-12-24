package com.gnurt.erp.modules.hrm.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Payroll payloads for /api/v1/hrm/payroll-runs (matches frontend/src/api/hrmApi.ts).
 */
public final class PayrollDtos {

    private PayrollDtos() {
    }

    public record GeneratePayrollRequest(
            @NotBlank(message = "Period month is required")
            @Pattern(regexp = "^\\d{4}-(0[1-9]|1[0-2])$", message = "Period month must be in YYYY-MM format")
            String periodMonth) {
    }

    public record PayrollLineResponse(
            UUID id,
            UUID employeeId,
            String employeeCode,
            String employeeName,
            BigDecimal baseSalary,
            BigDecimal workingDays,
            BigDecimal unpaidLeaveDays,
            BigDecimal allowanceAmount,
            BigDecimal deductionAmount,
            BigDecimal netSalary,
            BigDecimal grossSalary) {
    }

    public record PayrollRunResponse(
            UUID id,
            String payrollNo,
            String periodMonth,
            String status,
            BigDecimal totalGross,
            BigDecimal totalDeduction,
            BigDecimal totalNet,
            UUID approvedBy,
            Instant paidAt,
            UUID journalEntryId,
            long version,
            List<PayrollLineResponse> lines) {
    }
}
