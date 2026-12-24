package com.gnurt.erp.modules.masterdata.api.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Customer and supplier payloads for /api/v1/masterdata/{customers,suppliers}
 * (docs/design/issue-22-masterdata-partners-api.md).
 */
public final class PartnerDtos {

    private PartnerDtos() {
    }

    // ---------------------------------------------------------------- customers

    public record CustomerResponse(
            UUID id,
            String code,
            String name,
            String taxCode,
            String email,
            String phone,
            String address,
            int paymentTermsDays,
            BigDecimal creditLimit,
            boolean isActive,
            long version,
            Instant createdAt,
            Instant updatedAt) {
    }

    public record CreateCustomerRequest(
            @NotBlank(message = "Customer code is required")
            @Pattern(regexp = "^[A-Z0-9_-]+$", message = "Customer code must be uppercase letters, digits, dash or underscore")
            @Size(max = 32) String code,
            @NotBlank(message = "Customer name is required") @Size(max = 255) String name,
            @Size(max = 64) String taxCode,
            @Email(message = "Email must be a valid address") String email,
            @Size(max = 32) String phone,
            @Size(max = 255) String address,
            @Min(value = 0, message = "Payment terms must be >= 0")
            @Max(value = 365, message = "Payment terms must be <= 365") Integer paymentTermsDays,
            @DecimalMin(value = "0", message = "Credit limit must be >= 0") BigDecimal creditLimit,
            Boolean isActive) {
    }

    public record UpdateCustomerRequest(
            @Size(max = 255) String name,
            @Size(max = 64) String taxCode,
            @Email(message = "Email must be a valid address") String email,
            @Size(max = 32) String phone,
            @Size(max = 255) String address,
            @Min(value = 0, message = "Payment terms must be >= 0")
            @Max(value = 365, message = "Payment terms must be <= 365") Integer paymentTermsDays,
            @DecimalMin(value = "0", message = "Credit limit must be >= 0") BigDecimal creditLimit,
            Boolean isActive,
            String reason,
            Long version) {
    }

    public record ArSummaryResponse(
            UUID customerId,
            String customerCode,
            String customerName,
            BigDecimal creditLimit,
            BigDecimal totalReceivable,
            BigDecimal overdueAmount,
            int openInvoices,
            BigDecimal availableCredit) {
    }

    // ---------------------------------------------------------------- suppliers

    public record SupplierResponse(
            UUID id,
            String code,
            String name,
            String taxCode,
            String email,
            String phone,
            String address,
            int paymentTermsDays,
            boolean isActive,
            long version,
            Instant createdAt,
            Instant updatedAt) {
    }

    public record CreateSupplierRequest(
            @NotBlank(message = "Supplier code is required")
            @Pattern(regexp = "^[A-Z0-9_-]+$", message = "Supplier code must be uppercase letters, digits, dash or underscore")
            @Size(max = 32) String code,
            @NotBlank(message = "Supplier name is required") @Size(max = 255) String name,
            @Size(max = 64) String taxCode,
            @Email(message = "Email must be a valid address") String email,
            @Size(max = 32) String phone,
            @Size(max = 255) String address,
            @Min(value = 0, message = "Payment terms must be >= 0")
            @Max(value = 365, message = "Payment terms must be <= 365") Integer paymentTermsDays,
            Boolean isActive) {
    }

    public record UpdateSupplierRequest(
            @Size(max = 255) String name,
            @Size(max = 64) String taxCode,
            @Email(message = "Email must be a valid address") String email,
            @Size(max = 32) String phone,
            @Size(max = 255) String address,
            @Min(value = 0, message = "Payment terms must be >= 0")
            @Max(value = 365, message = "Payment terms must be <= 365") Integer paymentTermsDays,
            Boolean isActive,
            String reason,
            Long version) {
    }

    public record ApSummaryResponse(
            UUID supplierId,
            String supplierCode,
            String supplierName,
            BigDecimal totalPayable,
            BigDecimal overdueAmount,
            int openBills) {
    }
}
