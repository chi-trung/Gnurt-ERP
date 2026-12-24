package com.gnurt.erp.modules.inventory.application;

import com.gnurt.erp.modules.inventory.api.InventoryFacade;
import com.gnurt.erp.modules.inventory.api.dto.InventoryFacadeDtos.InventoryMovementCommand;
import com.gnurt.erp.modules.inventory.api.dto.InventoryFacadeDtos.StockMovementResult;
import com.gnurt.erp.modules.inventory.domain.MovementType;
import com.gnurt.erp.modules.inventory.domain.StockBalance;
import com.gnurt.erp.modules.inventory.domain.StockLedger;
import com.gnurt.erp.modules.inventory.infrastructure.StockBalanceRepository;
import com.gnurt.erp.modules.inventory.infrastructure.StockLedgerRepository;
import com.gnurt.erp.shared.exception.AppException;
import com.gnurt.erp.shared.exception.ErrorCode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.UUID;

/**
 * Moving Average Cost engine (docs/02-business-flows.md §1.3, docs/design/issue-7-inventory-mac-engine.md).
 *
 * <p>Every mutation takes a pessimistic {@code SELECT ... FOR UPDATE} lock on the affected
 * {@code stock_balances} row, updates the materialised balance and appends one immutable
 * {@code stock_ledger} row inside the same transaction.</p>
 */
@Service
public class InventoryService implements InventoryFacade {

    private final StockBalanceRepository balanceRepository;
    private final StockLedgerRepository ledgerRepository;

    public InventoryService(StockBalanceRepository balanceRepository,
                            StockLedgerRepository ledgerRepository) {
        this.balanceRepository = balanceRepository;
        this.ledgerRepository = ledgerRepository;
    }

    @Override
    @Transactional
    public StockMovementResult receive(InventoryMovementCommand command) {
        BigDecimal qty = requirePositiveQty(command.qty());
        BigDecimal unitCost = requireUnitCost(command.unitCost());
        MovementType type = requireMovementType(command.movementType(), MovementType.IN);

        StockBalance balance = lockBalance(command.warehouseId(), command.productId());
        balance.receive(qty, unitCost);
        balanceRepository.saveAndFlush(balance);

        return appendLedger(balance, type, qty.negate(), qty, unitCost, command);
    }

    @Override
    @Transactional
    public StockMovementResult issue(InventoryMovementCommand command) {
        BigDecimal qty = requirePositiveQty(command.qty());
        MovementType type = requireMovementType(command.movementType(), MovementType.OUT);

        StockBalance balance = lockBalance(command.warehouseId(), command.productId());
        BigDecimal unitCost = balance.getMovingAvgCost();
        balance.issue(qty);
        balanceRepository.saveAndFlush(balance);

        return appendLedger(balance, type, qty.negate(), qty, unitCost, command);
    }

    @Override
    @Transactional
    public StockMovementResult issueReserved(InventoryMovementCommand command) {
        BigDecimal qty = requirePositiveQty(command.qty());
        MovementType type = requireMovementType(command.movementType(), MovementType.OUT);

        StockBalance balance = lockBalance(command.warehouseId(), command.productId());
        BigDecimal unitCost = balance.getMovingAvgCost();
        balance.issueReserved(qty);
        balanceRepository.saveAndFlush(balance);

        return appendLedger(balance, type, qty.negate(), qty, unitCost, command);
    }

    @Override
    @Transactional
    public void reserve(UUID warehouseId, UUID productId, BigDecimal qty) {
        BigDecimal requiredQty = requirePositiveQty(qty);
        StockBalance balance = lockBalance(warehouseId, productId);
        balance.reserve(requiredQty);
        balanceRepository.saveAndFlush(balance);
    }

    @Override
    @Transactional
    public void releaseReservation(UUID warehouseId, UUID productId, BigDecimal qty) {
        BigDecimal releaseQty = requirePositiveQty(qty);
        StockBalance balance = lockBalance(warehouseId, productId);
        balance.releaseReservation(releaseQty);
        balanceRepository.saveAndFlush(balance);
    }

    /**
     * Ensures the balance row exists, then locks it with SELECT ... FOR UPDATE.
     */
    StockBalance lockBalance(UUID warehouseId, UUID productId) {
        if (warehouseId == null || productId == null) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "Warehouse and product are required");
        }
        balanceRepository.insertIfAbsent(warehouseId, productId);
        return balanceRepository.findForUpdate(warehouseId, productId)
                .orElseThrow(() -> new AppException(ErrorCode.INTERNAL_ERROR,
                        "Stock balance could not be initialised for " + warehouseId + "/" + productId));
    }

    private StockMovementResult appendLedger(StockBalance balance, MovementType type, BigDecimal qtyDelta,
                                            BigDecimal qty, BigDecimal unitCost,
                                            InventoryMovementCommand command) {
        BigDecimal totalCost = qty.multiply(unitCost).setScale(StockBalance.SCALE, RoundingMode.HALF_UP);
        StockLedger ledger = new StockLedger(
                balance.getWarehouseId(), balance.getProductId(), type, qtyDelta, unitCost, totalCost,
                balance.getOnHandQty(), balance.getMovingAvgCost(),
                command.referenceType(), command.referenceId(), command.referenceNo(),
                command.movementDate() != null ? command.movementDate() : Instant.now(), command.notes());
        StockLedger saved = ledgerRepository.save(ledger);
        return new StockMovementResult(saved.getId(), balance.getWarehouseId(), balance.getProductId(), type,
                qtyDelta, unitCost, totalCost, balance.getOnHandQty(), balance.getMovingAvgCost());
    }

    private BigDecimal requirePositiveQty(BigDecimal qty) {
        if (qty == null || qty.signum() <= 0) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "Quantity must be greater than zero",
                    java.util.List.of(new AppException.FieldIssue("qty", "Quantity must be > 0")));
        }
        return qty.setScale(StockBalance.SCALE, RoundingMode.HALF_UP);
    }

    private BigDecimal requireUnitCost(BigDecimal unitCost) {
        if (unitCost == null || unitCost.signum() < 0) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "Unit cost must be >= 0",
                    java.util.List.of(new AppException.FieldIssue("unitCost", "Unit cost is required and must be >= 0")));
        }
        return unitCost.setScale(StockBalance.SCALE, RoundingMode.HALF_UP);
    }

    private MovementType requireMovementType(MovementType type, MovementType fallback) {
        return type == null ? fallback : type;
    }
}
