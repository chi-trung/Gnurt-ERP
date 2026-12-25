package com.gnurt.erp.modules.sales.api.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Payloads for /api/v1/sales/price-lists (issue #103). Field names match
 * frontend/src/api/phase7OpsApi.ts.
 */
public final class PriceListDtos {

    private PriceListDtos() {
    }

    public record PriceListRuleRequest(
            @NotNull(message = "Product is required") UUID productId,
            @NotNull(message = "Minimum quantity is required")
            @DecimalMin(value = "0.0001", message = "Minimum quantity must be greater than zero") BigDecimal minQty,
            @NotNull(message = "Unit price is required")
            @DecimalMin(value = "0", message = "Unit price must be >= 0") BigDecimal unitPrice,
            @DecimalMin(value = "0", message = "Discount rate must be >= 0")
            @DecimalMax(value = "100", message = "Discount rate must be <= 100") BigDecimal discountRate,
            @Size(max = 255) String notes) {
    }

    public record SavePriceListRequest(
            @NotBlank(message = "Code is required")
            @Pattern(regexp = "^[A-Z0-9_-]+$", message = "Code must be uppercase letters, digits, dash or underscore")
            @Size(max = 32) String code,
            @NotBlank(message = "Name is required") @Size(max = 128) String name,
            @NotBlank(message = "Tier is required") String tier,
            @Size(max = 8) String currency,
            @NotNull(message = "Effective from date is required") LocalDate effectiveFrom,
            LocalDate effectiveTo,
            Boolean isActive,
            @NotEmpty(message = "At least one price list rule is required")
            List<@Valid PriceListRuleRequest> rules,
            Long version) {
    }

    public record PriceListRuleDto(
            UUID id,
            UUID productId,
            String sku,
            String productName,
            BigDecimal minQty,
            BigDecimal unitPrice,
            BigDecimal discountRate,
            String notes) {
    }

    public record PriceListDto(
            UUID id,
            String code,
            String name,
            String tier,
            String currency,
            LocalDate effectiveFrom,
            LocalDate effectiveTo,
            boolean isActive,
            Integer ruleCount,
            long version,
            List<PriceListRuleDto> rules) {
    }

    public record ResolvedPriceDto(
            boolean matched,
            UUID priceListId,
            String priceListCode,
            String priceListName,
            String tier,
            String currency,
            BigDecimal unitPrice,
            BigDecimal discountRate,
            BigDecimal minQty,
            BigDecimal finalUnitPrice,
            LocalDate asOfDate) {
    }
}
