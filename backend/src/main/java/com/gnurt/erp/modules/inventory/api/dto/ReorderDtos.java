package com.gnurt.erp.modules.inventory.api.dto;

import jakarta.validation.constraints.NotEmpty;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Auto-reorder suggestion payloads (issue #104). Field names match
 * frontend/src/api/phase7OpsApi.ts.
 */
public final class ReorderDtos {

    private ReorderDtos() {
    }

    public record ReorderSuggestionDto(
            UUID id,
            UUID warehouseId,
            String warehouseCode,
            String warehouseName,
            UUID productId,
            String sku,
            String productName,
            String uomCode,
            UUID preferredSupplierId,
            String preferredSupplierName,
            BigDecimal availableQty,
            BigDecimal incomingPoQty,
            BigDecimal minStockLevel,
            BigDecimal maxStockLevel,
            BigDecimal suggestedQty,
            String status,
            UUID generatedPrId,
            String generatedPrNo,
            Instant createdAt,
            Instant updatedAt) {
    }

    public record ScanReorderResultDto(
            int scannedCount,
            int createdCount,
            int updatedCount,
            long openCount) {
    }

    public record GenerateDraftPrRequest(
            @NotEmpty(message = "At least one suggestion id is required") List<UUID> suggestionIds) {
    }

    public record GenerateDraftPrResponse(
            List<UUID> createdPrIds,
            List<String> createdPrNos,
            int convertedCount) {
    }

    public record DismissReorderRequest(String reason) {
    }
}
