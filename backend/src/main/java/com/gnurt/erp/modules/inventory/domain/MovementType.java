package com.gnurt.erp.modules.inventory.domain;

/**
 * Stock movement kinds (docs/03-database-erd.md V3 — stock_ledger.movement_type).
 */
public enum MovementType {
    IN,
    OUT,
    TRANSFER_IN,
    TRANSFER_OUT,
    ADJ_IN,
    ADJ_OUT,
    RETURN_IN,
    OPENING
}
