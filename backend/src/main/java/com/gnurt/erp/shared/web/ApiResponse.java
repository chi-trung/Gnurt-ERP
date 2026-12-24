package com.gnurt.erp.shared.web;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.gnurt.erp.shared.exception.ErrorCode;

import java.time.Instant;
import java.util.List;

/**
 * Standard API envelope (docs/04-api-conventions.md §1).
 *
 * <pre>
 * success: { success: true,  data: {...}, message: "OK", timestamp, traceId }
 * error:   { success: false, error: { code, message, details }, timestamp, traceId }
 * </pre>
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiResponse<T>(
        boolean success,
        T data,
        String message,
        ApiError error,
        Instant timestamp,
        String traceId) {

    public static <T> ApiResponse<T> ok(T data) {
        return new ApiResponse<>(true, data, "OK", null, Instant.now(), TraceIdFilter.currentTraceId());
    }

    public static <T> ApiResponse<T> ok(T data, String message) {
        return new ApiResponse<>(true, data, message, null, Instant.now(), TraceIdFilter.currentTraceId());
    }

    public static ApiResponse<Void> ok() {
        return ok(null, "OK");
    }

    public static ApiResponse<Void> failure(ErrorCode errorCode, String message, List<ApiError.FieldIssue> details) {
        return failure(new ApiError(errorCode.name(), message, details));
    }

    public static ApiResponse<Void> failure(ApiError error) {
        return new ApiResponse<>(false, null, null, error, Instant.now(), TraceIdFilter.currentTraceId());
    }
}
