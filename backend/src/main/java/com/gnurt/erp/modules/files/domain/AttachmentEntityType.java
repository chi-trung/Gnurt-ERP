package com.gnurt.erp.modules.files.domain;

import com.gnurt.erp.shared.exception.AppException;
import com.gnurt.erp.shared.exception.ErrorCode;

import java.util.List;

/**
 * Business document types an attachment can be linked to (mirrors the CHECK constraint of
 * document_attachments.entity_type in V15__init_attachments.sql).
 */
public enum AttachmentEntityType {
    PO, PR, GRN, SO, DO, INVOICE, BILL, PAYMENT, ADJUSTMENT, TRANSFER,
    CUSTOMER, SUPPLIER, PRODUCT, EMPLOYEE, LEAVE_REQUEST, PAYROLL_RUN,
    JOURNAL_ENTRY, OTHER;

    public static AttachmentEntityType parse(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "entityType is required",
                    List.of(new AppException.FieldIssue("entityType", "entityType is required")));
        }
        try {
            return AttachmentEntityType.valueOf(raw.trim().toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "Unsupported entityType " + raw,
                    List.of(new AppException.FieldIssue("entityType",
                            "Must be one of " + java.util.Arrays.toString(values()))));
        }
    }
}
