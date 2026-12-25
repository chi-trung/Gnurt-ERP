package com.gnurt.erp.modules.approvals.api;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

/**
 * Public boundary of the approval rules engine (issue #108). Submitting modules call
 * {@link #initiate} inside their own transaction; the engine never depends on those modules.
 */
public interface ApprovalEngineFacade {

    /**
     * Starts a multi-level approval instance when an active rule matches the document type and
     * amount. Idempotent: an existing PENDING instance for the same document is returned as-is.
     */
    Optional<ApprovalInstanceSummary> initiate(String docType, UUID docId, String docNo, BigDecimal amount);

    record ApprovalInstanceSummary(UUID id, String docType, UUID docId, String docNo,
                                   String status, int currentStep, int totalSteps) {
    }
}
