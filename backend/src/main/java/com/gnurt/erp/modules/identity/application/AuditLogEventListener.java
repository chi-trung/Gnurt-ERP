package com.gnurt.erp.modules.identity.application;

import com.gnurt.erp.shared.audit.AuditLogEvent;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Persists {@link AuditLogEvent}s after the publishing transaction commits, so a rolled-back
 * business transaction never leaves a phantom audit row. Events published outside a transaction
 * are still handled (fallbackExecution).
 */
@Component
public class AuditLogEventListener {

    private final AuditLogService auditLogService;

    public AuditLogEventListener(AuditLogService auditLogService) {
        this.auditLogService = auditLogService;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onAuditLogEvent(AuditLogEvent event) {
        auditLogService.record(event);
    }
}
