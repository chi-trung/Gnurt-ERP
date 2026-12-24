package com.gnurt.erp.modules.inventory.domain;

import com.gnurt.erp.shared.domain.AuditableEntity;
import com.gnurt.erp.shared.exception.AppException;
import com.gnurt.erp.shared.exception.ErrorCode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.UUID;

/**
 * Materialised stock state per (warehouse, product) with Moving Average Cost.
 *
 * <p>Invariants enforced here and by DB CHECK constraints (AGENTS.md §2):
 * {@code on_hand >= 0}, {@code reserved >= 0}, {@code on_hand >= reserved}.</p>
 */
@Entity
@Table(name = "stock_balances")
public class StockBalance extends AuditableEntity {

    public static final int SCALE = 4;

    @Column(name = "warehouse_id", nullable = false)
    private UUID warehouseId;

    @Column(name = "product_id", nullable = false)
    private UUID productId;

    @Column(name = "on_hand_qty", nullable = false, precision = 19, scale = 4)
    private BigDecimal onHandQty = BigDecimal.ZERO.setScale(SCALE, RoundingMode.HALF_UP);

    @Column(name = "reserved_qty", nullable = false, precision = 19, scale = 4)
    private BigDecimal reservedQty = BigDecimal.ZERO.setScale(SCALE, RoundingMode.HALF_UP);

    @Column(name = "moving_avg_cost", nullable = false, precision = 19, scale = 4)
    private BigDecimal movingAvgCost = BigDecimal.ZERO.setScale(SCALE, RoundingMode.HALF_UP);

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected StockBalance() {
        // JPA
    }

    public StockBalance(UUID warehouseId, UUID productId) {
        this.warehouseId = warehouseId;
        this.productId = productId;
    }

    public UUID getWarehouseId() {
        return warehouseId;
    }

    public UUID getProductId() {
        return productId;
    }

    public BigDecimal getOnHandQty() {
        return onHandQty;
    }

    public BigDecimal getReservedQty() {
        return reservedQty;
    }

    public BigDecimal getMovingAvgCost() {
        return movingAvgCost;
    }

    public long getVersion() {
        return version;
    }

    /** available = on_hand - reserved (docs/01-domain-overview.md glossary). */
    public BigDecimal availableQty() {
        return onHandQty.subtract(reservedQty);
    }

    /**
     * Goods receipt (docs/02-business-flows.md §1.3):
     * {@code newAvg = (oldQty * oldAvg + inQty * inCost) / (oldQty + inQty)}.
     */
    public void receive(BigDecimal qty, BigDecimal unitCost) {
        BigDecimal newQty = onHandQty.add(qty);
        BigDecimal oldValue = onHandQty.multiply(movingAvgCost);
        BigDecimal inValue = qty.multiply(unitCost);
        BigDecimal newValue = oldValue.add(inValue);
        if (newQty.signum() > 0) {
            movingAvgCost = newValue.divide(newQty, SCALE, RoundingMode.HALF_UP);
        }
        onHandQty = newQty.setScale(SCALE, RoundingMode.HALF_UP);
    }

    public void reserve(BigDecimal qty) {
        if (availableQty().compareTo(qty) < 0) {
            throw insufficient(qty);
        }
        reservedQty = reservedQty.add(qty).setScale(SCALE, RoundingMode.HALF_UP);
    }

    public void releaseReservation(BigDecimal qty) {
        if (reservedQty.compareTo(qty) < 0) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Cannot release " + qty.stripTrailingZeros().toPlainString()
                            + " reserved units; only " + reservedQty.stripTrailingZeros().toPlainString()
                            + " are reserved.");
        }
        reservedQty = reservedQty.subtract(qty).setScale(SCALE, RoundingMode.HALF_UP);
    }

    /** Issues stock that was previously reserved; OUT movements never change MAC. */
    public void issueReserved(BigDecimal qty) {
        if (reservedQty.compareTo(qty) < 0 || availableQty().compareTo(qty) < 0) {
            throw insufficient(qty);
        }
        onHandQty = onHandQty.subtract(qty).setScale(SCALE, RoundingMode.HALF_UP);
        reservedQty = reservedQty.subtract(qty).setScale(SCALE, RoundingMode.HALF_UP);
    }

    /** Issues unreserved stock (transfer out, adjustment shortage); MAC is unchanged. */
    public void issue(BigDecimal qty) {
        if (availableQty().compareTo(qty) < 0) {
            throw insufficient(qty);
        }
        onHandQty = onHandQty.subtract(qty).setScale(SCALE, RoundingMode.HALF_UP);
    }

    private AppException insufficient(BigDecimal qty) {
        return new AppException(ErrorCode.INSUFFICIENT_STOCK,
                "Available stock is " + availableQty().stripTrailingZeros().toPlainString()
                        + ", requested " + qty.stripTrailingZeros().toPlainString() + ".");
    }
}
