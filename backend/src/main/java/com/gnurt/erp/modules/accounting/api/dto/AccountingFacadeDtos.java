package com.gnurt.erp.modules.accounting.api.dto;

import com.gnurt.erp.modules.accounting.domain.JournalSourceType;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Commands and results exchanged through {@code AccountingFacade}
 * (docs/design/issue-10-accounting-journal-engine.md).
 */
public final class AccountingFacadeDtos {

    private AccountingFacadeDtos() {
    }

    public record JournalLineCommand(
            String accountCode,
            String partnerType,
            UUID partnerId,
            BigDecimal debit,
            BigDecimal credit,
            String lineNote) {
    }

    public record JournalEntryCommand(
            LocalDate postingDate,
            String description,
            JournalSourceType sourceType,
            UUID sourceId,
            String sourceNo,
            List<JournalLineCommand> lines) {
    }

    public record JournalEntryResult(
            UUID entryId,
            String entryNo,
            LocalDate postingDate,
            BigDecimal totalDebit,
            BigDecimal totalCredit) {
    }
}
