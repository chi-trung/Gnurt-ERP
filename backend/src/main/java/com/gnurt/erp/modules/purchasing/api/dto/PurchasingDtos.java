package com.gnurt.erp.modules.purchasing.api.dto;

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
 * REST payloads for /api/v1/purchasing (matches frontend/src/api/purchasingApi.ts).
 */
public final class PurchasingDtos {

    private PurchasingDtos() {
    }

    // ---------------------------------------------------------------- requisitions

    public record RequisitionLineRequest(
            @NotNull(message = "Product is required") UUID productId,
            @NotNull(message = "Quantity is required")
            @DecimalMin(value = "0.0001", message = "Quantity must be greater than zero") BigDecimal qty,
            @DecimalMin(value = "0", message = "Estimated price must be >= 0") BigDecimal estimatedPrice,
            String notes) {
    }

    public record SaveRequisitionRequest(
            UUID branchId,
            @NotNull(message = "Request date is required") LocalDate requestDate,
            LocalDate neededDate,
            @Size(max = 255) String notes,
            @NotEmpty(message = "At least one requisition line is required")
            List<@Valid RequisitionLineRequest> lines) {
    }

    public record RequisitionLineResponse(
            UUID id,
            UUID productId,
            String sku,
            String productName,
            BigDecimal qty,
            BigDecimal estimatedPrice,
            String notes) {
    }

    public record RequisitionResponse(
            UUID id,
            String prNo,
            UUID branchId,
            String branchCode,
            UUID requesterId,
            String requesterName,
            LocalDate requestDate,
            LocalDate neededDate,
            BigDecimal totalEstimatedAmount,
            String status,
            String notes,
            UUID approvedBy,
            Instant approvedAt,
            long version,
            List<RequisitionLineResponse> lines) {
    }

    // ---------------------------------------------------------------- purchase orders

    public record PoLineRequest(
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

    public record SavePurchaseOrderRequest(
            UUID prId,
            @NotNull(message = "Supplier is required") UUID supplierId,
            @NotNull(message = "Warehouse is required") UUID warehouseId,
            @NotNull(message = "Order date is required") LocalDate orderDate,
            LocalDate expectedDate,
            @Size(max = 255) String notes,
            @NotEmpty(message = "At least one purchase order line is required")
            List<@Valid PoLineRequest> lines,
            Long version) {
    }

    public record ConvertRequisitionRequest(
            @NotNull(message = "Supplier is required") UUID supplierId,
            @NotNull(message = "Warehouse is required") UUID warehouseId,
            LocalDate orderDate,
            LocalDate expectedDate,
            @Size(max = 255) String notes) {
    }

    public record PoLineResponse(
            UUID id,
            UUID productId,
            String sku,
            String productName,
            String uomCode,
            BigDecimal orderedQty,
            BigDecimal receivedQty,
            BigDecimal unitPrice,
            BigDecimal discountRate,
            BigDecimal taxRate,
            BigDecimal lineTotal) {
    }

    public record PurchaseOrderResponse(
            UUID id,
            String poNo,
            UUID prId,
            UUID supplierId,
            String supplierName,
            UUID warehouseId,
            String warehouseCode,
            LocalDate orderDate,
            LocalDate expectedDate,
            String status,
            BigDecimal subtotal,
            BigDecimal discountAmount,
            BigDecimal taxAmount,
            BigDecimal totalAmount,
            String notes,
            UUID approvedBy,
            Instant approvedAt,
            long version,
            List<PoLineResponse> lines) {
    }

    public record ReasonRequest(
            @NotBlank(message = "A reason is required") @Size(max = 255) String reason) {
    }
}
