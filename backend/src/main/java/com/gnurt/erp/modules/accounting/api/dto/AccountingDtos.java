package com.gnurt.erp.modules.accounting.api.dto;

import com.gnurt.erp.modules.accounting.domain.JournalSourceType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * REST payloads for /api/v1/accounting (matches frontend/src/api/accountingApi.ts).
 */
public final class AccountingDtos {

    private AccountingDtos() {
    }

    // ---------------------------------------------------------------- fiscal periods

    public record FiscalPeriodResponse(
            UUID id,
            String code,
            LocalDate startDate,
            LocalDate endDate,
            String status,
            Instant closedAt) {
    }

    public record CreateFiscalPeriodRequest(
            @NotBlank(message = "Period code is required") @Size(max = 16) String code,
            @NotNull(message = "Start date is required") LocalDate startDate,
            @NotNull(message = "End date is required") LocalDate endDate) {
    }

    public record PeriodActionRequest(String reason) {
    }

    // ---------------------------------------------------------------- journal entries

    public record JournalLineRequest(
            @NotNull(message = "Account is required") UUID accountId,
            String partnerType,
            UUID partnerId,
            @DecimalMin(value = "0", message = "Debit must be >= 0") BigDecimal debit,
            @DecimalMin(value = "0", message = "Credit must be >= 0") BigDecimal credit,
            String lineNote) {
    }

    public record CreateJournalEntryRequest(
            @NotNull(message = "Posting date is required") LocalDate postingDate,
            @NotBlank(message = "Description is required") @Size(max = 255) String description,
            JournalSourceType sourceType,
            UUID sourceId,
            String sourceNo,
            @NotEmpty(message = "At least two journal lines are required")
            List<@Valid JournalLineRequest> lines) {
    }

    public record JournalLineResponse(
            UUID id,
            UUID accountId,
            String accountCode,
            String accountName,
            String partnerType,
            UUID partnerId,
            BigDecimal debit,
            BigDecimal credit,
            String lineNote) {
    }

    public record JournalEntryResponse(
            UUID id,
            String entryNo,
            LocalDate postingDate,
            String description,
            String sourceType,
            UUID sourceId,
            String sourceNo,
            BigDecimal totalDebit,
            BigDecimal totalCredit,
            String status,
            UUID reversedById,
            Instant postedAt,
            long version,
            List<JournalLineResponse> lines) {
    }

    public record ReverseJournalEntryRequest(
            @NotBlank(message = "A reversal reason is required") @Size(max = 255) String reason) {
    }

    // ---------------------------------------------------------------- reports

    public record TrialBalanceRowResponse(
            UUID id,
            String accountCode,
            String accountName,
            String accountType,
            BigDecimal totalDebit,
            BigDecimal totalCredit) {
    }

    public record GeneralLedgerRowResponse(
            UUID entryId,
            String entryNo,
            LocalDate postingDate,
            UUID accountId,
            String accountCode,
            String accountName,
            String description,
            BigDecimal debit,
            BigDecimal credit,
            BigDecimal runningBalance) {
    }

    public record ProfitAndLossResponse(
            BigDecimal revenue,
            BigDecimal salesReturns,
            BigDecimal cogs,
            BigDecimal grossProfit,
            BigDecimal operatingExpenses,
            BigDecimal netProfit) {
    }

    public record AgingRowResponse(
            UUID id,
            String partnerCode,
            String partnerName,
            BigDecimal current,
            BigDecimal days1To30,
            BigDecimal days31To60,
            BigDecimal days61To90,
            BigDecimal days90Plus,
            BigDecimal total) {
    }
}
