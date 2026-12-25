package com.gnurt.erp.modules.notifications.application;

import com.gnurt.erp.shared.audit.AuditLogEvent;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.Locale;
import java.util.Map;

/**
 * Turns document submit/approve/reject audit events into in-app notifications (issue #109).
 */
@Component
public class NotificationAuditListener {

    private static final Map<String, String> DOC_TYPES = Map.of(
            "PURCHASE_REQUISITION", "PR",
            "PURCHASE_ORDER", "PO",
            "SALES_ORDER", "SO",
            "STOCK_ADJUSTMENT", "STOCK_ADJUSTMENT",
            "LEAVE_REQUEST", "LEAVE_REQUEST");

    private static final Map<String, String> APPROVER_ROLES = Map.of(
            "PR", "PURCHASING",
            "PO", "DIRECTOR",
            "SO", "DIRECTOR",
            "STOCK_ADJUSTMENT", "DIRECTOR",
            "LEAVE_REQUEST", "HR");

    private static final Map<String, String> OWNER_ROLES = Map.of(
            "PR", "PURCHASING",
            "PO", "PURCHASING",
            "SO", "SALES",
            "STOCK_ADJUSTMENT", "WAREHOUSE",
            "LEAVE_REQUEST", "HR");

    private final NotificationService notificationService;

    public NotificationAuditListener(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onAuditEvent(AuditLogEvent event) {
        if (event == null || event.action() == null || event.entityType() == null) {
            return;
        }
        String docType = DOC_TYPES.get(event.entityType());
        if (docType == null) {
            return;
        }
        String action = event.action().toUpperCase(Locale.ROOT);
        String suffix;
        String label;
        String roleCode;
        if (action.endsWith("_SUBMIT")) {
            suffix = "SUBMIT";
            label = "submitted for approval";
            roleCode = APPROVER_ROLES.get(docType);
        } else if (action.endsWith("_APPROVE")) {
            suffix = "APPROVE";
            label = "approved";
            roleCode = OWNER_ROLES.get(docType);
        } else if (action.endsWith("_REJECT")) {
            suffix = "REJECT";
            label = "rejected";
            roleCode = OWNER_ROLES.get(docType);
        } else {
            return;
        }
        String docNo = event.entityNo() == null ? "" : event.entityNo();
        String severity = "REJECT".equals(suffix) ? "WARNING" : "INFO";
        notificationService.publish(null, roleCode, severity,
                docType + " " + docNo + " " + label,
                docType + " " + docNo + " was " + label + ".", docType, event.entityId());
    }
}
