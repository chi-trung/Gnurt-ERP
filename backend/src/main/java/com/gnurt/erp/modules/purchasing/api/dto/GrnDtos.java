package com.gnurt.erp.modules.purchasing.api.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Payloads for /api/v1/inventory/grns (docs/design/issue-25-grn-supplier-bill-api.md).
 */
public final class GrnDtos {

    private GrnDtos() {
    }

    public record GrnLineRequest(
            @NotNull(message = "PO line is required") UUID poLineId,
            @NotNull(message = "Received quantity is required")
            @DecimalMin(value = "0.0001", message = "Received quantity must be greater than zero")
            BigDecimal receivedQty) {
    }

    public record SaveGrnRequest(
            @NotNull(message = "Purchase order is required") UUID poId,
            @NotNull(message = "Receipt date is required") LocalDate receiptDate,
            @Size(max = 255) String notes,
            @NotEmpty(message = "At least one goods receipt line is required")
            List<@Valid GrnLineRequest> lines) {
    }

    public record GrnLineResponse(
            UUID id,
            UUID poLineId,
            UUID productId,
            String sku,
            String productName,
            BigDecimal receivedQty,
            BigDecimal unitCost) {
    }

    public record GrnResponse(
            UUID id,
            String grnNo,
            UUID poId,
            String poNo,
            UUID supplierId,
            String supplierName,
            UUID warehouseId,
            String warehouseCode,
            LocalDate receiptDate,
            String status,
            String notes,
            UUID confirmedBy,
            Instant confirmedAt,
            long version,
            List<GrnLineResponse> lines) {
    }
}
