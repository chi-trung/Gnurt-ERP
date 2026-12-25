package com.gnurt.erp.modules.accounting.api.dto;

import jakarta.validation.constraints.NotEmpty;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Bank reconciliation payloads (issue #106). Field names match
 * frontend/src/api/phase7GovApi.ts.
 */
public final class BankReconciliationDtos {

    private BankReconciliationDtos() {
    }

    public record BankStatementDto(
            UUID id,
            String statementNo,
            String accountCode,
            String fileName,
            Instant importedAt,
            int totalLines,
            int matchedLines) {
    }

    public record BankStatementLineDto(
            UUID id,
            UUID statementId,
            LocalDate txDate,
            String reference,
            String description,
            BigDecimal amount,
            String matchStatus,
            String suggestedDocType,
            UUID suggestedDocId,
            String suggestedDocNo,
            BigDecimal confidence,
            UUID paymentId) {
    }

    public record ReconcileLineOverride(
            UUID lineId,
            String docType,
            UUID docId) {
    }

    public record ReconcileBankLinesRequest(
            @NotEmpty(message = "At least one statement line id is required") List<UUID> lineIds,
            List<ReconcileLineOverride> overrides) {
    }

    public record ReconcileBankLinesResult(
            int reconciledCount,
            List<UUID> paymentIds,
            List<BankStatementLineDto> lines) {
    }
}
