package com.gnurt.erp.modules.inventory.domain;

import com.gnurt.erp.shared.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Immutable, append-only stock movement (AGENTS.md §2.6). Rows are never updated or deleted.
 */
@Entity
@Table(name = "stock_ledger")
public class StockLedger extends BaseEntity {

    @Column(name = "warehouse_id", nullable = false)
    private UUID warehouseId;

    @Column(name = "product_id", nullable = false)
    private UUID productId;

    @Enumerated(EnumType.STRING)
    @Column(name = "movement_type", nullable = false, length = 16)
    private MovementType movementType;

    @Column(name = "qty_delta", nullable = false, precision = 19, scale = 4)
    private BigDecimal qtyDelta;

    @Column(name = "unit_cost", nullable = false, precision = 19, scale = 4)
    private BigDecimal unitCost;

    @Column(name = "total_cost", nullable = false, precision = 19, scale = 4)
    private BigDecimal totalCost;

    @Column(name = "balance_after", nullable = false, precision = 19, scale = 4)
    private BigDecimal balanceAfter;

    @Column(name = "avg_cost_after", nullable = false, precision = 19, scale = 4)
    private BigDecimal avgCostAfter;

    @Column(name = "reference_type", length = 32)
    private String referenceType;

    @Column(name = "reference_id")
    private UUID referenceId;

    @Column(name = "reference_no", length = 64)
    private String referenceNo;

    @Column(name = "movement_date", nullable = false)
    private Instant movementDate;

    @Column(name = "notes")
    private String notes;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "created_by", updatable = false)
    private UUID createdBy;

    protected StockLedger() {
        // JPA
    }

    public StockLedger(UUID warehouseId, UUID productId, MovementType movementType, BigDecimal qtyDelta,
                       BigDecimal unitCost, BigDecimal totalCost, BigDecimal balanceAfter,
                       BigDecimal avgCostAfter, String referenceType, UUID referenceId, String referenceNo,
                       Instant movementDate, String notes) {
        this.warehouseId = warehouseId;
        this.productId = productId;
        this.movementType = movementType;
        this.qtyDelta = qtyDelta;
        this.unitCost = unitCost;
        this.totalCost = totalCost;
        this.balanceAfter = balanceAfter;
        this.avgCostAfter = avgCostAfter;
        this.referenceType = referenceType;
        this.referenceId = referenceId;
        this.referenceNo = referenceNo;
        this.movementDate = movementDate;
        this.notes = notes;
    }

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
        if (movementDate == null) {
            movementDate = createdAt;
        }
    }

    public UUID getWarehouseId() {
        return warehouseId;
    }

    public UUID getProductId() {
        return productId;
    }

    public MovementType getMovementType() {
        return movementType;
    }

    public BigDecimal getQtyDelta() {
        return qtyDelta;
    }

    public BigDecimal getUnitCost() {
        return unitCost;
    }

    public BigDecimal getTotalCost() {
        return totalCost;
    }

    public BigDecimal getBalanceAfter() {
        return balanceAfter;
    }

    public BigDecimal getAvgCostAfter() {
        return avgCostAfter;
    }

    public String getReferenceType() {
        return referenceType;
    }

    public UUID getReferenceId() {
        return referenceId;
    }

    public String getReferenceNo() {
        return referenceNo;
    }

    public Instant getMovementDate() {
        return movementDate;
    }

    public String getNotes() {
        return notes;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
