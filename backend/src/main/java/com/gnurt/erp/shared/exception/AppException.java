package com.gnurt.erp.shared.exception;

import java.util.List;

/**
 * Base class for every domain-level failure. Handled centrally by GlobalExceptionHandler
 * and never swallowed silently (AGENTS.md §4).
 */
public class AppException extends RuntimeException {

    private final ErrorCode errorCode;
    private final List<FieldIssue> details;

    public AppException(ErrorCode errorCode, String message) {
        this(errorCode, message, List.of());
    }

    public AppException(ErrorCode errorCode, String message, List<FieldIssue> details) {
        super(message);
        this.errorCode = errorCode;
        this.details = details == null ? List.of() : List.copyOf(details);
    }

    public AppException(ErrorCode errorCode) {
        this(errorCode, errorCode.defaultMessage());
    }

    public ErrorCode errorCode() {
        return errorCode;
    }

    public List<FieldIssue> details() {
        return details;
    }

    /**
     * Optional per-field detail entry rendered inside the error envelope's `details` array.
     */
    public record FieldIssue(String field, String message) {
    }
}
