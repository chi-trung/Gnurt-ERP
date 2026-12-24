package com.gnurt.erp.modules.inventory.api.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Read payloads for /api/v1/inventory/balances and /ledger.
 * Cost fields are omitted unless the caller holds {@code inventory:cost:read}.
 */
public final class InventoryDtos {

    private InventoryDtos() {
    }

    public record StockBalanceResponse(
            UUID id,
            UUID warehouseId,
            String warehouseCode,
            UUID productId,
            String sku,
            String productName,
            String uomCode,
            BigDecimal onHandQty,
            BigDecimal reservedQty,
            BigDecimal availableQty,
            @JsonInclude(JsonInclude.Include.NON_NULL) BigDecimal movingAvgCost,
            BigDecimal minStockLevel,
            boolean isLowStock) {
    }

    public record StockLedgerResponse(
            UUID id,
            Instant movementDate,
            UUID warehouseId,
            String warehouseCode,
            UUID productId,
            String sku,
            String productName,
            String movementType,
            BigDecimal qtyDelta,
            @JsonInclude(JsonInclude.Include.NON_NULL) BigDecimal unitCost,
            @JsonInclude(JsonInclude.Include.NON_NULL) BigDecimal totalCost,
            BigDecimal balanceAfter,
            @JsonInclude(JsonInclude.Include.NON_NULL) BigDecimal avgCostAfter,
            String referenceType,
            String referenceNo,
            String notes) {
    }
}
