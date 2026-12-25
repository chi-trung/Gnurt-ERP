package com.gnurt.erp.shared.exception;

import org.springframework.http.HttpStatus;

/**
 * Canonical error codes exposed by the API envelope.
 * Source of truth: docs/04-api-conventions.md (Standard Error Codes).
 */
public enum ErrorCode {

    VALIDATION_ERROR(HttpStatus.BAD_REQUEST, "Invalid request payload"),
    INVALID_STATE_TRANSITION(HttpStatus.BAD_REQUEST, "Document action is not allowed in the current status"),
    UNBALANCED_JOURNAL_ENTRY(HttpStatus.BAD_REQUEST, "Journal entry debits and credits must balance"),
    FISCAL_PERIOD_CLOSED(HttpStatus.BAD_REQUEST, "Posting date falls inside a closed fiscal period"),

    UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "Authentication is required"),
    FORBIDDEN(HttpStatus.FORBIDDEN, "You do not have permission to perform this action"),

    RESOURCE_NOT_FOUND(HttpStatus.NOT_FOUND, "Requested resource was not found"),

    DUPLICATE_RESOURCE(HttpStatus.CONFLICT, "Resource already exists"),
    OPTIMISTIC_LOCK_CONFLICT(HttpStatus.CONFLICT, "Record was modified by another user, please reload and retry"),

    INSUFFICIENT_STOCK(HttpStatus.UNPROCESSABLE_ENTITY, "Available stock is insufficient"),
    CREDIT_LIMIT_EXCEEDED(HttpStatus.UNPROCESSABLE_ENTITY, "Customer credit limit would be exceeded"),
    OVER_RECEIVING_NOT_ALLOWED(HttpStatus.UNPROCESSABLE_ENTITY, "Received quantity exceeds the remaining ordered quantity"),
    THREE_WAY_MATCH_FAILED(HttpStatus.UNPROCESSABLE_ENTITY, "Supplier bill does not match the purchase order and goods receipt"),

    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "Unexpected server error");

    private final HttpStatus status;
    private final String defaultMessage;

    ErrorCode(HttpStatus status, String defaultMessage) {
        this.status = status;
        this.defaultMessage = defaultMessage;
    }

    public HttpStatus status() {
        return status;
    }

    public String defaultMessage() {
        return defaultMessage;
    }
}
