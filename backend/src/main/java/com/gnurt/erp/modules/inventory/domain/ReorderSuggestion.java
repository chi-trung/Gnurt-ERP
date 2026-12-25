package com.gnurt.erp.modules.inventory.domain;

import com.gnurt.erp.shared.domain.AuditableEntity;
import com.gnurt.erp.shared.exception.AppException;
import com.gnurt.erp.shared.exception.ErrorCode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.UUID;

/**
 * Auto-reorder suggestion for one (warehouse, product) pair (V20__init_reorder_suggestions.sql,
 * issue #104).
 */
@Entity
@Table(name = "reorder_suggestions")
public class ReorderSuggestion extends AuditableEntity {

    @Column(name = "warehouse_id", nullable = false)
    private UUID warehouseId;

    @Column(name = "product_id", nullable = false)
    private UUID productId;

    @Column(name = "preferred_supplier_id")
    private UUID preferredSupplierId;

    @Column(name = "available_qty", nullable = false, precision = 19, scale = 4)
    private BigDecimal availableQty = BigDecimal.ZERO;

    @Column(name = "incoming_po_qty", nullable = false, precision = 19, scale = 4)
    private BigDecimal incomingPoQty = BigDecimal.ZERO;

    @Column(name = "min_stock_level", nullable = false, precision = 19, scale = 4)
    private BigDecimal minStockLevel = BigDecimal.ZERO;

    @Column(name = "max_stock_level", precision = 19, scale = 4)
    private BigDecimal maxStockLevel;

    @Column(name = "suggested_qty", nullable = false, precision = 19, scale = 4)
    private BigDecimal suggestedQty = BigDecimal.ZERO;

    @Column(name = "status", nullable = false, length = 24)
    private String status = "OPEN";

    @Column(name = "generated_pr_id")
    private UUID generatedPrId;

    protected ReorderSuggestion() {
        // JPA
    }

    public ReorderSuggestion(UUID warehouseId, UUID productId, UUID preferredSupplierId) {
        this.warehouseId = warehouseId;
        this.productId = productId;
        this.preferredSupplierId = preferredSupplierId;
        this.status = "OPEN";
    }

    public void updateFigures(UUID preferredSupplierId, BigDecimal availableQty, BigDecimal incomingPoQty,
                              BigDecimal minStockLevel, BigDecimal maxStockLevel, BigDecimal suggestedQty) {
        this.preferredSupplierId = preferredSupplierId;
        this.availableQty = scale(availableQty);
        this.incomingPoQty = scale(incomingPoQty);
        this.minStockLevel = scale(minStockLevel);
        this.maxStockLevel = maxStockLevel == null ? null : scale(maxStockLevel);
        this.suggestedQty = scale(suggestedQty);
    }

    public void markConverted(UUID prId) {
        if (!"OPEN".equals(status)) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Only OPEN suggestions can be converted (current status " + status + ")");
        }
        this.status = "CONVERTED";
        this.generatedPrId = prId;
    }

    public void dismiss() {
        if (!"OPEN".equals(status)) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Only OPEN suggestions can be dismissed (current status " + status + ")");
        }
        this.status = "DISMISSED";
    }

    public UUID getWarehouseId() {
        return warehouseId;
    }

    public UUID getProductId() {
        return productId;
    }

    public UUID getPreferredSupplierId() {
        return preferredSupplierId;
    }

    public BigDecimal getAvailableQty() {
        return availableQty;
    }

    public BigDecimal getIncomingPoQty() {
        return incomingPoQty;
    }

    public BigDecimal getMinStockLevel() {
        return minStockLevel;
    }

    public BigDecimal getMaxStockLevel() {
        return maxStockLevel;
    }

    public BigDecimal getSuggestedQty() {
        return suggestedQty;
    }

    public String getStatus() {
        return status;
    }

    public UUID getGeneratedPrId() {
        return generatedPrId;
    }

    private static BigDecimal scale(BigDecimal value) {
        return (value == null ? BigDecimal.ZERO : value).setScale(4, RoundingMode.HALF_UP);
    }
}
