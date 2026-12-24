package com.gnurt.erp.modules.inventory.api;

import com.gnurt.erp.modules.inventory.api.dto.InventoryFacadeDtos.InventoryMovementCommand;
import com.gnurt.erp.modules.inventory.api.dto.InventoryFacadeDtos.StockMovementResult;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Public boundary of the inventory module — the ONLY entry point for other modules
 * (purchasing, sales, accounting) to touch stock (AGENTS.md §1, issue #7).
 *
 * <p>Every method runs in the caller's transaction so receipts/issues stay atomic with the
 * business document that triggered them.</p>
 */
public interface InventoryFacade {

    /** Receipt at a known unit cost (GRN, transfer in, adjustment surplus, sales return). */
    StockMovementResult receive(InventoryMovementCommand command);

    /** Unreserved issue at the current moving average cost (transfer out, adjustment shortage). */
    StockMovementResult issue(InventoryMovementCommand command);

    /** Issue consuming a prior reservation (delivery order confirmation). */
    StockMovementResult issueReserved(InventoryMovementCommand command);

    /** Reserves available stock for an approved sales order. Throws INSUFFICIENT_STOCK (422). */
    void reserve(UUID warehouseId, UUID productId, BigDecimal qty);

    /** Releases a reservation (cancelled sales order). */
    void releaseReservation(UUID warehouseId, UUID productId, BigDecimal qty);
}
