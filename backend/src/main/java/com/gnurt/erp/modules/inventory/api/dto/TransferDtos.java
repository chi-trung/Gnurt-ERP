package com.gnurt.erp.modules.inventory.api.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Payloads for /api/v1/inventory/transfers (docs/design/issue-24-stock-transfers-adjustments-api.md).
 */
public final class TransferDtos {

    private TransferDtos() {
    }

    public record TransferLineRequest(
            @NotNull(message = "Product is required") UUID productId,
            @NotNull(message = "Quantity is required")
            @DecimalMin(value = "0.0001", message = "Quantity must be greater than zero") BigDecimal qty) {
    }

    public record SaveTransferRequest(
            @NotNull(message = "Source warehouse is required") UUID fromWarehouseId,
            @NotNull(message = "Destination warehouse is required") UUID toWarehouseId,
            @NotNull(message = "Transfer date is required") LocalDate transferDate,
            @Size(max = 255) String notes,
            @NotEmpty(message = "At least one transfer line is required")
            List<@Valid TransferLineRequest> lines) {
    }

    public record TransferLineResponse(
            UUID productId,
            String sku,
            String productName,
            BigDecimal qty,
            @JsonInclude(JsonInclude.Include.NON_NULL) BigDecimal unitCost) {
    }

    public record TransferResponse(
            UUID id,
            String transferNo,
            UUID fromWarehouseId,
            String fromWarehouseCode,
            UUID toWarehouseId,
            String toWarehouseCode,
            LocalDate transferDate,
            String status,
            String notes,
            long version,
            List<TransferLineResponse> lines) {
    }
}
