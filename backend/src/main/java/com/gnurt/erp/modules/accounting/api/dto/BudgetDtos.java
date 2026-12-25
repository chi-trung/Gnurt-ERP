package com.gnurt.erp.modules.accounting.api.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Departmental budget payloads (issue #107). Field names match
 * frontend/src/api/phase7GovApi.ts.
 */
public final class BudgetDtos {

    private BudgetDtos() {
    }

    public record SaveBudgetRequest(
            @NotNull(message = "Fiscal period is required") UUID fiscalPeriodId,
            @NotNull(message = "Department is required") UUID departmentId,
            @NotNull(message = "Account is required") UUID accountId,
            @NotNull(message = "Budget amount is required")
            @DecimalMin(value = "0", message = "Budget amount must be >= 0") BigDecimal budgetAmount,
            @DecimalMin(value = "0", message = "Warning threshold must be >= 0")
            @DecimalMax(value = "100", message = "Warning threshold must be <= 100") BigDecimal warningThresholdPct,
            @Size(max = 255) String notes,
            Long version) {
    }

    public record DepartmentBudgetDto(
            UUID id,
            UUID fiscalPeriodId,
            String fiscalPeriodCode,
            UUID departmentId,
            String departmentCode,
            String departmentName,
            UUID accountId,
            String accountCode,
            String accountName,
            BigDecimal budgetAmount,
            BigDecimal warningThresholdPct,
            String notes,
            long version) {
    }

    public record BudgetVsActualRowDto(
            UUID id,
            UUID fiscalPeriodId,
            String fiscalPeriodCode,
            UUID departmentId,
            String departmentCode,
            String departmentName,
            UUID accountId,
            String accountCode,
            String accountName,
            BigDecimal budgetAmount,
            BigDecimal actualAmount,
            BigDecimal remainingAmount,
            BigDecimal utilizationPct,
            BigDecimal warningThresholdPct,
            String status,
            String notes,
            long version) {
    }
}
