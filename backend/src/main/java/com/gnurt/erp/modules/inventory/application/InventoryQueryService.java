package com.gnurt.erp.modules.inventory.application;

import com.gnurt.erp.modules.inventory.api.dto.InventoryDtos.StockBalanceResponse;
import com.gnurt.erp.modules.inventory.api.dto.InventoryDtos.StockLedgerResponse;
import com.gnurt.erp.modules.inventory.domain.MovementType;
import com.gnurt.erp.modules.inventory.domain.StockBalance;
import com.gnurt.erp.modules.inventory.domain.StockLedger;
import com.gnurt.erp.modules.inventory.infrastructure.StockBalanceRepository;
import com.gnurt.erp.modules.inventory.infrastructure.StockLedgerRepository;
import com.gnurt.erp.modules.masterdata.api.MasterDataDtosFacade.ProductInfo;
import com.gnurt.erp.modules.masterdata.api.MasterDataDtosFacade.WarehouseInfo;
import com.gnurt.erp.modules.masterdata.api.MasterDataFacade;
import com.gnurt.erp.shared.web.PageResponse;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Read side of the inventory module (balances + immutable ledger).
 */
@Service
public class InventoryQueryService {

    private final StockBalanceRepository balanceRepository;
    private final StockLedgerRepository ledgerRepository;
    private final MasterDataFacade masterDataFacade;

    public InventoryQueryService(StockBalanceRepository balanceRepository,
                                 StockLedgerRepository ledgerRepository,
                                 MasterDataFacade masterDataFacade) {
        this.balanceRepository = balanceRepository;
        this.ledgerRepository = ledgerRepository;
        this.masterDataFacade = masterDataFacade;
    }

    @Transactional(readOnly = true)
    public PageResponse<StockBalanceResponse> listBalances(String search, UUID warehouseId, boolean lowStockOnly,
                                                           Pageable pageable) {
        Set<UUID> matchingProductIds = null;
        if (search != null && !search.isBlank()) {
            matchingProductIds = masterDataFacade.findProductIdsMatching(search);
            if (matchingProductIds.isEmpty()) {
                return new PageResponse<>(List.of(), pageable.getPageNumber(), pageable.getPageSize(), 0, 0);
            }
        }
        final Set<UUID> productFilter = matchingProductIds;

        Specification<StockBalance> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (warehouseId != null) {
                predicates.add(cb.equal(root.get("warehouseId"), warehouseId));
            }
            if (productFilter != null) {
                predicates.add(root.get("productId").in(productFilter));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };

        if (lowStockOnly) {
            List<StockBalanceResponse> all = balanceRepository.findAll(spec, Pageable.unpaged()).stream()
                    .map(this::toBalanceResponse)
                    .filter(StockBalanceResponse::isLowStock)
                    .toList();
            return paginate(all, pageable);
        }

        Page<StockBalance> page = balanceRepository.findAll(spec, pageable);
        return PageResponse.of(page, this::toBalanceResponse);
    }

    @Transactional(readOnly = true)
    public PageResponse<StockLedgerResponse> listLedger(UUID warehouseId, UUID productId, MovementType movementType,
                                                        LocalDate fromDate, LocalDate toDate, Pageable pageable) {
        Specification<StockLedger> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (warehouseId != null) {
                predicates.add(cb.equal(root.get("warehouseId"), warehouseId));
            }
            if (productId != null) {
                predicates.add(cb.equal(root.get("productId"), productId));
            }
            if (movementType != null) {
                predicates.add(cb.equal(root.get("movementType"), movementType));
            }
            if (fromDate != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("movementDate"), startOfDay(fromDate)));
            }
            if (toDate != null) {
                predicates.add(cb.lessThan(root.get("movementDate"), startOfDay(toDate.plusDays(1))));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        Page<StockLedger> page = ledgerRepository.findAll(spec, pageable);
        return PageResponse.of(page, this::toLedgerResponse);
    }

    private StockBalanceResponse toBalanceResponse(StockBalance balance) {
        ProductInfo product = masterDataFacade.findProduct(balance.getProductId()).orElse(null);
        WarehouseInfo warehouse = masterDataFacade.findWarehouse(balance.getWarehouseId()).orElse(null);
        BigDecimal minStock = product == null || product.minStockLevel() == null
                ? BigDecimal.ZERO : product.minStockLevel();
        BigDecimal available = balance.availableQty().setScale(4, RoundingMode.HALF_UP);
        boolean lowStock = available.compareTo(minStock) <= 0;
        BigDecimal movingAvgCost = CostVisibility.canReadCost()
                ? balance.getMovingAvgCost() : null;

        return new StockBalanceResponse(
                balance.getId(), balance.getWarehouseId(),
                warehouse != null ? warehouse.code() : null,
                balance.getProductId(),
                product != null ? product.sku() : null,
                product != null ? product.name() : null,
                product != null ? product.uomCode() : null,
                balance.getOnHandQty(), balance.getReservedQty(), available,
                movingAvgCost, minStock, lowStock);
    }

    private StockLedgerResponse toLedgerResponse(StockLedger ledger) {
        ProductInfo product = masterDataFacade.findProduct(ledger.getProductId()).orElse(null);
        WarehouseInfo warehouse = masterDataFacade.findWarehouse(ledger.getWarehouseId()).orElse(null);
        boolean showCost = CostVisibility.canReadCost();
        return new StockLedgerResponse(
                ledger.getId(), ledger.getMovementDate(), ledger.getWarehouseId(),
                warehouse != null ? warehouse.code() : null,
                ledger.getProductId(),
                product != null ? product.sku() : null,
                product != null ? product.name() : null,
                ledger.getMovementType().name(), ledger.getQtyDelta(),
                showCost ? ledger.getUnitCost() : null,
                showCost ? ledger.getTotalCost() : null,
                ledger.getBalanceAfter(),
                showCost ? ledger.getAvgCostAfter() : null,
                ledger.getReferenceType(), ledger.getReferenceNo(), ledger.getNotes());
    }

    private <T> PageResponse<T> paginate(List<T> items, Pageable pageable) {
        int page = pageable.getPageNumber();
        int size = pageable.getPageSize();
        int from = Math.min(page * size, items.size());
        int to = Math.min(from + size, items.size());
        List<T> slice = items.subList(from, to);
        int totalPages = size == 0 ? 0 : (int) Math.ceil((double) items.size() / size);
        return new PageResponse<>(List.copyOf(slice), page, size, items.size(), totalPages);
    }

    private Instant startOfDay(LocalDate date) {
        return date.atStartOfDay(ZoneOffset.UTC).toInstant();
    }
}
