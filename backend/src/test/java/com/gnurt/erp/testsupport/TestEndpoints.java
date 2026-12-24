package com.gnurt.erp.testsupport;

import com.gnurt.erp.shared.exception.AppException;
import com.gnurt.erp.shared.exception.ErrorCode;
import com.gnurt.erp.shared.web.ApiResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.List;

/**
 * Test-only endpoints used to verify the shared API envelope and error handling.
 * Never shipped outside the test classpath.
 */
@RestController
@RequestMapping("/api/v1/test-support")
public class TestEndpoints {

    @GetMapping("/ok")
    public ApiResponse<String> ok() {
        return ApiResponse.ok("pong");
    }

    @GetMapping("/domain-error")
    public ApiResponse<Void> domainError() {
        throw new AppException(ErrorCode.INSUFFICIENT_STOCK,
                "Available stock for SKU-LAP-001 in WH-HCM is 3, requested 5.",
                List.of(new AppException.FieldIssue("lines[0].qty", "Exceeds available stock (3)")));
    }

    @GetMapping("/unexpected-error")
    public ApiResponse<Void> unexpectedError() {
        throw new IllegalStateException("boom - internal detail that must never leak");
    }

    @PostMapping("/validate")
    public ApiResponse<String> validate(@Valid @RequestBody SampleRequest request) {
        return ApiResponse.ok(request.sku());
    }

    @PostMapping("/approve-order")
    @PreAuthorize("hasAuthority('sales:order:approve')")
    public ApiResponse<String> approveOrder() {
        return ApiResponse.ok("approved");
    }

    public record SampleRequest(
            @NotBlank(message = "SKU must not be blank") String sku,
            @Positive(message = "Quantity must be greater than zero") BigDecimal qty) {
    }
}
