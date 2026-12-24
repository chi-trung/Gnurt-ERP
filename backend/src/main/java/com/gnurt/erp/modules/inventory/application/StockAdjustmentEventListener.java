package com.gnurt.erp.modules.inventory.application;

import com.gnurt.erp.modules.inventory.api.event.StockAdjustmentApprovedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Records the GL instruction emitted by an approved stock adjustment. Until the accounting
 * module (issue #10) is wired in, this listener only logs the instruction — no fake journal
 * rows are written.
 */
@Component
public class StockAdjustmentEventListener {

    private static final Logger log = LoggerFactory.getLogger(StockAdjustmentEventListener.class);

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onAdjustmentApproved(StockAdjustmentApprovedEvent event) {
        event.instructions().forEach(line -> log.info(
                "Stock adjustment {} GL instruction: account {} debit {} credit {}",
                event.adjustmentNo(), line.accountCode(), line.debit(), line.credit()));
    }
}
