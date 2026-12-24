package com.gnurt.erp.modules.inventory.api.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.validation.Valid;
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
 * Payloads for /api/v1/inventory/adjustments (docs/design/issue-24-stock-transfers-adjustments-api.md).
 */
public final class AdjustmentDtos {

    private AdjustmentDtos() {
    }

    public record AdjustmentLineRequest(
            @NotNull(message = "Product is required") UUID productId,
            @NotNull(message = "Counted quantity is required")
            @DecimalMin(value = "0", message = "Counted quantity must be >= 0") BigDecimal countedQty) {
    }

    public record SaveAdjustmentRequest(
            @NotNull(message = "Warehouse is required") UUID warehouseId,
            @NotNull(message = "Adjustment date is required") LocalDate adjustmentDate,
            @NotBlank(message = "A reason is required for a stock adjustment")
            @Size(max = 255) String reason,
            @NotEmpty(message = "At least one adjustment line is required")
            List<@Valid AdjustmentLineRequest> lines) {
    }

    public record RejectAdjustmentRequest(
            @NotBlank(message = "A rejection reason is required") @Size(max = 255) String reason) {
    }

    public record AdjustmentLineResponse(
            UUID productId,
            String sku,
            String productName,
            BigDecimal systemQty,
            BigDecimal countedQty,
            BigDecimal varianceQty,
            @JsonInclude(JsonInclude.Include.NON_NULL) BigDecimal unitCost) {
    }

    public record AdjustmentResponse(
            UUID id,
            String adjustmentNo,
            UUID warehouseId,
            String warehouseCode,
            LocalDate adjustmentDate,
            String reason,
            String status,
            UUID approvedBy,
            Instant approvedAt,
            long version,
            List<AdjustmentLineResponse> lines) {
    }
}
