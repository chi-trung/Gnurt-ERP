package com.gnurt.erp.modules.inventory.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Serial number & warranty payloads (issue #105). Field names match
 * frontend/src/api/phase7OpsApi.ts.
 */
public final class StockSerialDtos {

    private StockSerialDtos() {
    }

    public record StockSerialDto(
            UUID id,
            String serialNo,
            UUID productId,
            String sku,
            String productName,
            UUID warehouseId,
            String warehouseCode,
            String warehouseName,
            String status,
            UUID grnId,
            String grnNo,
            UUID supplierId,
            String supplierName,
            UUID customerId,
            String customerName,
            UUID doId,
            String doNo,
            LocalDate receivedDate,
            LocalDate deliveredDate,
            LocalDate warrantyEndDate,
            Integer warrantyMonths,
            String notes,
            long version) {
    }

    public record WarrantyLookupDto(
            String serialNo,
            UUID productId,
            String sku,
            String productName,
            String warehouseCode,
            String warehouseName,
            String status,
            String supplierName,
            String grnNo,
            String doNo,
            String customerName,
            LocalDate receivedDate,
            LocalDate deliveredDate,
            LocalDate warrantyEndDate,
            Integer warrantyMonths,
            boolean underWarranty,
            Long daysRemaining,
            String notes) {
    }

    public record RegisterSerialsRequest(
            @NotNull(message = "Product is required") UUID productId,
            @NotNull(message = "Warehouse is required") UUID warehouseId,
            UUID grnId,
            UUID supplierId,
            LocalDate receivedDate,
            @NotEmpty(message = "At least one serial number is required")
            List<@NotBlank(message = "Serial number must not be blank") @Size(max = 128) String> serialNumbers,
            @Size(max = 255) String notes) {
    }

    public record RegisterSerialsResponse(
            int registeredCount,
            List<StockSerialDto> serials) {
    }

    public record DispatchSerialsRequest(
            UUID doId,
            UUID customerId,
            LocalDate deliveredDate,
            @NotEmpty(message = "At least one serial number is required")
            List<@NotBlank(message = "Serial number must not be blank") String> serialNumbers) {
    }
}
