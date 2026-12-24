package com.gnurt.erp.modules.inventory.api.event;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Published when a stock adjustment is approved so the accounting module can post the
 * journal entry (DR 5020 / CR 1200 for a shortage, DR 1200 / CR 5030 for a surplus).
 * The accounting module consumes this event through its own listener once issue #10 lands;
 * inventory never imports accounting internals (AGENTS.md §1 acyclic rule).
 */
public record StockAdjustmentApprovedEvent(
        UUID adjustmentId,
        String adjustmentNo,
        UUID warehouseId,
        LocalDate adjustmentDate,
        List<JournalInstruction> instructions) {

    public record JournalInstruction(String accountCode, BigDecimal debit, BigDecimal credit) {
    }
}
