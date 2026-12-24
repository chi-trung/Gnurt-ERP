package com.gnurt.erp.modules.sales.api.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * REST payloads for /api/v1/sales (matches frontend/src/api/salesApi.ts).
 * Cost fields (cost_price / moving_avg_cost / gross_margin) are never part of these DTOs.
 */
public final class SalesDtos {

    private SalesDtos() {
    }

    // ---------------------------------------------------------------- quotations

    public record QuotationLineRequest(
            @NotNull(message = "Product is required") UUID productId,
            @NotNull(message = "Quantity is required")
            @DecimalMin(value = "0.0001", message = "Quantity must be greater than zero") BigDecimal qty,
            @NotNull(message = "Unit price is required")
            @DecimalMin(value = "0", message = "Unit price must be >= 0") BigDecimal unitPrice,
            @DecimalMin(value = "0", message = "Discount rate must be >= 0")
            @DecimalMax(value = "100", message = "Discount rate must be <= 100") BigDecimal discountRate,
            @DecimalMin(value = "0", message = "Tax rate must be >= 0")
            @DecimalMax(value = "100", message = "Tax rate must be <= 100") BigDecimal taxRate) {
    }

    public record SaveQuotationRequest(
            @NotNull(message = "Customer is required") UUID customerId,
            @NotNull(message = "Quote date is required") LocalDate quoteDate,
            LocalDate validUntil,
            @Size(max = 255) String notes,
            @NotEmpty(message = "At least one quotation line is required")
            List<@Valid QuotationLineRequest> lines) {
    }

    public record QuotationLineResponse(
            UUID id,
            UUID productId,
            String sku,
            String productName,
            BigDecimal qty,
            BigDecimal unitPrice,
            BigDecimal discountRate,
            BigDecimal taxRate,
            BigDecimal lineTotal) {
    }

    public record QuotationResponse(
            UUID id,
            String qtNo,
            UUID customerId,
            String customerName,
            UUID salespersonId,
            LocalDate quoteDate,
            LocalDate validUntil,
            String status,
            BigDecimal subtotal,
            BigDecimal discountAmount,
            BigDecimal taxAmount,
            BigDecimal totalAmount,
            String notes,
            long version,
            List<QuotationLineResponse> lines) {
    }

    public record ConvertQuotationRequest(
            @NotNull(message = "Warehouse is required") UUID warehouseId,
            LocalDate orderDate,
            LocalDate expectedDeliveryDate,
            @Size(max = 255) String notes) {
    }

    // ---------------------------------------------------------------- sales orders

    public record SalesOrderLineRequest(
            @NotNull(message = "Product is required") UUID productId,
            @NotNull(message = "Ordered quantity is required")
            @DecimalMin(value = "0.0001", message = "Ordered quantity must be greater than zero") BigDecimal orderedQty,
            @NotNull(message = "Unit price is required")
            @DecimalMin(value = "0", message = "Unit price must be >= 0") BigDecimal unitPrice,
            @DecimalMin(value = "0", message = "Discount rate must be >= 0")
            @DecimalMax(value = "100", message = "Discount rate must be <= 100") BigDecimal discountRate,
            @DecimalMin(value = "0", message = "Tax rate must be >= 0")
            @DecimalMax(value = "100", message = "Tax rate must be <= 100") BigDecimal taxRate) {
    }

    public record SaveSalesOrderRequest(
            @NotNull(message = "Customer is required") UUID customerId,
            @NotNull(message = "Warehouse is required") UUID warehouseId,
            @NotNull(message = "Order date is required") LocalDate orderDate,
            LocalDate expectedDeliveryDate,
            @Size(max = 255) String notes,
            @NotEmpty(message = "At least one sales order line is required")
            List<@Valid SalesOrderLineRequest> lines,
            Long version) {
    }

    public record SalesOrderLineResponse(
            UUID id,
            UUID productId,
            String sku,
            String productName,
            String uomCode,
            BigDecimal orderedQty,
            BigDecimal reservedQty,
            BigDecimal deliveredQty,
            BigDecimal unitPrice,
            BigDecimal discountRate,
            BigDecimal taxRate,
            BigDecimal lineTotal) {
    }

    public record SalesOrderResponse(
            UUID id,
            String soNo,
            UUID qtId,
            UUID customerId,
            String customerName,
            UUID warehouseId,
            String warehouseCode,
            UUID salespersonId,
            LocalDate orderDate,
            LocalDate expectedDeliveryDate,
            String status,
            BigDecimal subtotal,
            BigDecimal discountAmount,
            BigDecimal taxAmount,
            BigDecimal totalAmount,
            String notes,
            UUID approvedBy,
            Instant approvedAt,
            long version,
            List<SalesOrderLineResponse> lines) {
    }

    public record ReasonRequest(
            @NotBlank(message = "A reason is required") @Size(max = 255) String reason) {
    }
}
