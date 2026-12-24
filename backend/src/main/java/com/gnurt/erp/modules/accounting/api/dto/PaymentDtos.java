package com.gnurt.erp.modules.accounting.api.dto;

import com.gnurt.erp.modules.accounting.domain.PaymentMethod;
import com.gnurt.erp.modules.accounting.domain.PaymentType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Payloads for /api/v1/accounting/payments (docs/design/issue-27-payments-allocation-api.md).
 * Response mirrors the `PaymentDto` shape in frontend/src/api/accountingApi.ts.
 */
public final class PaymentDtos {

    private PaymentDtos() {
    }

    public record AllocationRequest(
            @NotBlank(message = "Allocation target type is required")
            @Pattern(regexp = "SALES_INVOICE|SUPPLIER_BILL", message = "targetType must be SALES_INVOICE or SUPPLIER_BILL")
            String targetType,
            @NotNull(message = "Allocation target id is required") UUID targetId,
            @NotNull(message = "Allocated amount is required")
            @DecimalMin(value = "0.0001", message = "Allocated amount must be greater than zero")
            BigDecimal allocatedAmount) {
    }

    public record SavePaymentRequest(
            @NotNull(message = "Payment type is required") PaymentType paymentType,
            @NotBlank(message = "Partner type is required")
            @Pattern(regexp = "CUSTOMER|SUPPLIER", message = "partnerType must be CUSTOMER or SUPPLIER")
            String partnerType,
            @NotNull(message = "Partner is required") UUID partnerId,
            @NotNull(message = "Payment date is required") LocalDate paymentDate,
            @NotNull(message = "Payment method is required") PaymentMethod paymentMethod,
            @NotNull(message = "Amount is required")
            @DecimalMin(value = "0.0001", message = "Amount must be greater than zero") BigDecimal amount,
            String referenceNote,
            List<@Valid AllocationRequest> allocations,
            Long version) {
    }

    public record AllocationResponse(
            UUID id,
            String targetType,
            UUID targetId,
            BigDecimal allocatedAmount) {
    }

    public record PaymentResponse(
            UUID id,
            String paymentNo,
            String paymentType,
            String partnerType,
            UUID partnerId,
            String partnerName,
            LocalDate paymentDate,
            String paymentMethod,
            BigDecimal amount,
            String status,
            UUID journalEntryId,
            String referenceNote,
            long version,
            List<AllocationResponse> allocations) {
    }
}
