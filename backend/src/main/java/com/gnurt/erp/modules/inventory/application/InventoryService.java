package com.gnurt.erp.modules.inventory.application;

import com.gnurt.erp.modules.inventory.api.InventoryFacade;
import com.gnurt.erp.modules.inventory.api.dto.InventoryFacadeDtos.InventoryMovementCommand;
import com.gnurt.erp.modules.inventory.api.dto.InventoryFacadeDtos.StockMovementResult;
import com.gnurt.erp.modules.inventory.api.dto.InventoryFacadeDtos.TransferStockCommand;
import com.gnurt.erp.modules.inventory.api.dto.InventoryFacadeDtos.TransferStockResult;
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
import java.util.List;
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

        // Receipts record a positive qty_delta on the ledger.
        return appendLedger(balance, type, qty, qty, unitCost, command);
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

    @Override
    @Transactional
    public TransferStockResult transfer(TransferStockCommand command) {
        BigDecimal qty = requirePositiveQty(command.qty());
        if (command.fromWarehouseId() == null || command.toWarehouseId() == null) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "Source and destination warehouses are required");
        }
        if (command.fromWarehouseId().equals(command.toWarehouseId())) {
            throw new AppException(ErrorCode.VALIDATION_ERROR,
                    "Source and destination warehouses must be different");
        }

        balanceRepository.insertIfAbsent(command.fromWarehouseId(), command.productId());
        balanceRepository.insertIfAbsent(command.toWarehouseId(), command.productId());
        List<StockBalance> locked = balanceRepository.lockAllInOrder(
                List.of(command.fromWarehouseId(), command.toWarehouseId()), List.of(command.productId()));
        StockBalance source = locked.stream()
                .filter(b -> b.getWarehouseId().equals(command.fromWarehouseId()))
                .findFirst().orElseThrow(() -> new AppException(ErrorCode.INTERNAL_ERROR, "Source balance missing"));
        StockBalance destination = locked.stream()
                .filter(b -> b.getWarehouseId().equals(command.toWarehouseId()))
                .findFirst().orElseThrow(() -> new AppException(ErrorCode.INTERNAL_ERROR, "Destination balance missing"));

        BigDecimal unitCost = source.getMovingAvgCost();
        source.issue(qty);
        destination.receive(qty, unitCost);
        balanceRepository.saveAndFlush(source);
        balanceRepository.saveAndFlush(destination);

        Instant movementDate = command.movementDate() != null ? command.movementDate() : Instant.now();
        BigDecimal totalCost = qty.multiply(unitCost).setScale(StockBalance.SCALE, RoundingMode.HALF_UP);
        ledgerRepository.save(new StockLedger(source.getWarehouseId(), source.getProductId(),
                MovementType.TRANSFER_OUT, qty.negate(), unitCost, totalCost,
                source.getOnHandQty(), source.getMovingAvgCost(), command.referenceType(),
                command.referenceId(), command.referenceNo(), movementDate, command.notes()));
        ledgerRepository.save(new StockLedger(destination.getWarehouseId(), destination.getProductId(),
                MovementType.TRANSFER_IN, qty, unitCost, totalCost,
                destination.getOnHandQty(), destination.getMovingAvgCost(), command.referenceType(),
                command.referenceId(), command.referenceNo(), movementDate, command.notes()));

        return new TransferStockResult(unitCost, source.getOnHandQty(),
                destination.getOnHandQty(), destination.getMovingAvgCost());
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
