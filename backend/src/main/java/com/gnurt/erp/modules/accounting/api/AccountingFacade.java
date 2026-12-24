package com.gnurt.erp.modules.accounting.api;

import com.gnurt.erp.modules.accounting.api.dto.AccountingFacadeDtos.JournalEntryCommand;
import com.gnurt.erp.modules.accounting.api.dto.AccountingFacadeDtos.JournalEntryResult;

/**
 * Public boundary of the accounting module — the ONLY entry point for other modules to post
 * double-entry journal entries atomically inside their own transaction (issue #10).
 *
 * <p>Acyclic rule: accounting stores only {@code (source_type, source_id, source_no)} and never
 * imports purchasing, sales or inventory types.</p>
 */
public interface AccountingFacade {

    /**
     * Creates and posts a balanced journal entry in the caller's transaction.
     * Throws {@code UNBALANCED_JOURNAL_ENTRY} when lines are invalid and
     * {@code FISCAL_PERIOD_CLOSED} when the posting date falls inside a closed period.
     */
    JournalEntryResult postEntry(JournalEntryCommand command);
}
