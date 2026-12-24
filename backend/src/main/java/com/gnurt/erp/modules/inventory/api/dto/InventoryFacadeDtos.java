package com.gnurt.erp.modules.inventory.api.dto;

import com.gnurt.erp.modules.inventory.domain.MovementType;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Commands and results exchanged through {@code InventoryFacade} (docs/design/issue-7-inventory-mac-engine.md).
 */
public final class InventoryFacadeDtos {

    private InventoryFacadeDtos() {
    }

    /**
     * One stock movement request. {@code unitCost} is required for receipts
     * ({@code IN}, {@code TRANSFER_IN}, {@code ADJ_IN}, {@code RETURN_IN}, {@code OPENING}) and
     * ignored (current MAC is used) for issues.
     */
    public record InventoryMovementCommand(
            UUID warehouseId,
            UUID productId,
            BigDecimal qty,
            BigDecimal unitCost,
            MovementType movementType,
            String referenceType,
            UUID referenceId,
            String referenceNo,
            Instant movementDate,
            String notes) {
    }

    /** One inter-warehouse transfer line (moves qty from source MAC to destination MAC). */
    public record TransferStockCommand(
            UUID fromWarehouseId,
            UUID toWarehouseId,
            UUID productId,
            BigDecimal qty,
            String referenceType,
            UUID referenceId,
            String referenceNo,
            Instant movementDate,
            String notes) {
    }

    public record TransferStockResult(
            BigDecimal unitCost,
            BigDecimal sourceBalanceAfter,
            BigDecimal destinationBalanceAfter,
            BigDecimal destinationAvgCostAfter) {
    }

    public record StockMovementResult(
            UUID ledgerId,
            UUID warehouseId,
            UUID productId,
            MovementType movementType,
            BigDecimal qtyDelta,
            BigDecimal unitCost,
            BigDecimal totalCost,
            BigDecimal balanceAfter,
            BigDecimal avgCostAfter) {
    }
}
