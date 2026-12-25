package com.gnurt.erp.modules.inventory.application;

import com.gnurt.erp.modules.inventory.api.dto.ReorderDtos.GenerateDraftPrResponse;
import com.gnurt.erp.modules.inventory.api.dto.ReorderDtos.ReorderSuggestionDto;
import com.gnurt.erp.modules.inventory.api.dto.ReorderDtos.ScanReorderResultDto;
import com.gnurt.erp.modules.inventory.domain.ReorderSuggestion;
import com.gnurt.erp.modules.inventory.infrastructure.ReorderSuggestionRepository;
import com.gnurt.erp.modules.masterdata.api.MasterDataDtosFacade.ProductInfo;
import com.gnurt.erp.modules.masterdata.api.MasterDataDtosFacade.SupplierInfo;
import com.gnurt.erp.modules.masterdata.api.MasterDataDtosFacade.WarehouseInfo;
import com.gnurt.erp.modules.masterdata.api.MasterDataFacade;
import com.gnurt.erp.modules.purchasing.api.PurchasingFacade;
import com.gnurt.erp.modules.purchasing.api.PurchasingFacade.IncomingPoQty;
import com.gnurt.erp.modules.purchasing.api.PurchasingFacade.RequisitionDraft;
import com.gnurt.erp.modules.purchasing.api.PurchasingFacade.RequisitionDraftCommand;
import com.gnurt.erp.modules.purchasing.api.PurchasingFacade.RequisitionDraftLine;
import com.gnurt.erp.shared.audit.AuditLogEvent;
import com.gnurt.erp.shared.exception.AppException;
import com.gnurt.erp.shared.exception.ErrorCode;
import com.gnurt.erp.shared.web.PageResponse;
import jakarta.persistence.criteria.Predicate;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Auto-reorder scanner & draft PR suggestions (issue #104,
 * docs/design/issue-104-auto-reorder-scanner.md).
 *
 * <p>netAvailable = available_qty + incoming_po_qty; when it drops below min_stock_level the
 * suggested quantity is {@code max_stock_level - netAvailable} (or
 * {@code max(min_stock_level * 2 - netAvailable, min_stock_level)} without a max level).</p>
 */
@Service
public class ReorderSuggestionService {

    private static final BigDecimal TWO = new BigDecimal("2");
    private static final String STATUS_OPEN = "OPEN";

    private final ReorderSuggestionRepository repository;
    private final PurchasingFacade purchasingFacade;
    private final MasterDataFacade masterDataFacade;
    private final JdbcTemplate jdbcTemplate;
    private final ApplicationEventPublisher events;

    public ReorderSuggestionService(ReorderSuggestionRepository repository,
                                    PurchasingFacade purchasingFacade,
                                    MasterDataFacade masterDataFacade,
                                    JdbcTemplate jdbcTemplate,
                                    ApplicationEventPublisher events) {
        this.repository = repository;
        this.purchasingFacade = purchasingFacade;
        this.masterDataFacade = masterDataFacade;
        this.jdbcTemplate = jdbcTemplate;
        this.events = events;
    }

    @Transactional(readOnly = true)
    public PageResponse<ReorderSuggestionDto> list(String status, UUID warehouseId, String search,
                                                   Pageable pageable) {
        Set<UUID> matchingProducts = search == null || search.isBlank() ? null
                : masterDataFacade.findProductIdsMatching(search.trim());
        Specification<ReorderSuggestion> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (status != null && !status.isBlank()) {
                predicates.add(cb.equal(root.get("status"), status.trim().toUpperCase(java.util.Locale.ROOT)));
            }
            if (warehouseId != null) {
                predicates.add(cb.equal(root.get("warehouseId"), warehouseId));
            }
            if (matchingProducts != null) {
                if (matchingProducts.isEmpty()) {
                    predicates.add(cb.disjunction());
                } else {
                    predicates.add(root.get("productId").in(matchingProducts));
                }
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        Page<ReorderSuggestion> page = repository.findAll(spec, pageable);
        return PageResponse.of(page, this::toDto);
    }

    @Transactional
    public ScanReorderResultDto scan() {
        Map<String, BigDecimal> incomingByKey = new HashMap<>();
        for (IncomingPoQty incoming : purchasingFacade.findIncomingPurchaseOrderQty()) {
            incomingByKey.merge(key(incoming.warehouseId(), incoming.productId()),
                    scale(incoming.remainingQty()), BigDecimal::add);
        }

        List<BalanceRow> rows = jdbcTemplate.query("""
                select b.warehouse_id, b.product_id,
                       (b.on_hand_qty - b.reserved_qty) as available_qty,
                       p.min_stock_level, p.max_stock_level, p.preferred_supplier_id
                from stock_balances b
                join products p on p.id = b.product_id
                """, (rs, rowNum) -> new BalanceRow(
                rs.getObject("warehouse_id", UUID.class),
                rs.getObject("product_id", UUID.class),
                scale(rs.getBigDecimal("available_qty")),
                scale(rs.getBigDecimal("min_stock_level")),
                rs.getBigDecimal("max_stock_level") == null ? null : scale(rs.getBigDecimal("max_stock_level")),
                rs.getObject("preferred_supplier_id", UUID.class)));

        Map<String, ReorderSuggestion> openByKey = new HashMap<>();
        for (ReorderSuggestion suggestion : repository.findByStatus(STATUS_OPEN)) {
            openByKey.put(key(suggestion.getWarehouseId(), suggestion.getProductId()), suggestion);
        }

        int created = 0;
        int updated = 0;
        for (BalanceRow row : rows) {
            BigDecimal incoming = incomingByKey.getOrDefault(key(row.warehouseId(), row.productId()),
                    BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP));
            BigDecimal netAvailable = row.available().add(incoming);
            if (netAvailable.compareTo(row.minStockLevel()) >= 0) {
                continue;
            }
            BigDecimal suggested = row.maxStockLevel() != null
                    ? row.maxStockLevel().subtract(netAvailable).max(row.minStockLevel())
                    : row.minStockLevel().multiply(TWO).subtract(netAvailable).max(row.minStockLevel());
            suggested = scale(suggested);

            ReorderSuggestion suggestion = openByKey.get(key(row.warehouseId(), row.productId()));
            if (suggestion == null) {
                suggestion = new ReorderSuggestion(row.warehouseId(), row.productId(), row.preferredSupplierId());
                suggestion.updateFigures(row.preferredSupplierId(), row.available(), incoming,
                        row.minStockLevel(), row.maxStockLevel(), suggested);
                repository.save(suggestion);
                created++;
            } else {
                suggestion.updateFigures(row.preferredSupplierId(), row.available(), incoming,
                        row.minStockLevel(), row.maxStockLevel(), suggested);
                repository.save(suggestion);
                updated++;
            }
        }
        repository.flush();
        return new ScanReorderResultDto(rows.size(), created, updated, repository.countByStatus(STATUS_OPEN));
    }

    @Transactional
    public GenerateDraftPrResponse generateDraftPr(List<UUID> suggestionIds) {
        if (suggestionIds == null || suggestionIds.isEmpty()) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "At least one suggestion id is required",
                    List.of(new AppException.FieldIssue("suggestionIds", "Must not be empty")));
        }
        List<ReorderSuggestion> suggestions = new ArrayList<>();
        for (UUID id : suggestionIds) {
            ReorderSuggestion suggestion = repository.findById(id)
                    .orElseThrow(() -> new AppException(ErrorCode.RESOURCE_NOT_FOUND,
                            "Reorder suggestion not found: " + id));
            if (!STATUS_OPEN.equals(suggestion.getStatus())) {
                throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                        "Reorder suggestion " + id + " is " + suggestion.getStatus() + " and cannot be converted");
            }
            suggestions.add(suggestion);
        }

        // group by the branch of the warehouse (PRs are branch-scoped)
        Map<UUID, List<ReorderSuggestion>> byBranch = new LinkedHashMap<>();
        for (ReorderSuggestion suggestion : suggestions) {
            WarehouseInfo warehouse = masterDataFacade.findWarehouse(suggestion.getWarehouseId())
                    .orElseThrow(() -> new AppException(ErrorCode.RESOURCE_NOT_FOUND,
                            "Warehouse not found: " + suggestion.getWarehouseId()));
            byBranch.computeIfAbsent(warehouse.branchId(), branchId -> new ArrayList<>()).add(suggestion);
        }

        List<UUID> createdPrIds = new ArrayList<>();
        List<String> createdPrNos = new ArrayList<>();
        int converted = 0;
        for (Map.Entry<UUID, List<ReorderSuggestion>> group : byBranch.entrySet()) {
            List<RequisitionDraftLine> lines = new ArrayList<>();
            StringBuilder notes = new StringBuilder("Auto-reorder suggestions");
            for (ReorderSuggestion suggestion : group.getValue()) {
                BigDecimal estimatedPrice = standardCostOf(suggestion.getProductId());
                lines.add(new RequisitionDraftLine(suggestion.getProductId(), suggestion.getSuggestedQty(),
                        estimatedPrice));
                if (suggestion.getPreferredSupplierId() != null) {
                    masterDataFacade.findSupplier(suggestion.getPreferredSupplierId())
                            .map(SupplierInfo::name)
                            .ifPresent(name -> notes.append(" | ").append(name));
                }
            }
            RequisitionDraft draft = purchasingFacade.createDraftRequisition(new RequisitionDraftCommand(
                    group.getKey(), LocalDate.now().plusDays(7), truncate(notes.toString(), 250), lines));
            createdPrIds.add(draft.id());
            createdPrNos.add(draft.prNo());
            for (ReorderSuggestion suggestion : group.getValue()) {
                suggestion.markConverted(draft.id());
                repository.save(suggestion);
                converted++;
            }
        }
        repository.flush();
        events.publishEvent(AuditLogEvent.of("REORDER_GENERATE_PR", "REORDER_SUGGESTION", null, null, null,
                Map.of("createdPrs", String.valueOf(createdPrIds.size()),
                        "converted", String.valueOf(converted))));
        return new GenerateDraftPrResponse(createdPrIds, createdPrNos, converted);
    }

    @Transactional
    public ReorderSuggestionDto dismiss(UUID id, String reason) {
        ReorderSuggestion suggestion = repository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.RESOURCE_NOT_FOUND,
                        "Reorder suggestion not found: " + id));
        suggestion.dismiss();
        repository.saveAndFlush(suggestion);
        events.publishEvent(AuditLogEvent.of("REORDER_DISMISS", "REORDER_SUGGESTION", suggestion.getId(), null,
                null, Map.of("reason", reason == null ? "" : reason)));
        return toDto(suggestion);
    }

    // ---------------------------------------------------------------- helpers

    private BigDecimal standardCostOf(UUID productId) {
        List<BigDecimal> costs = jdbcTemplate.query(
                "select standard_cost from products where id = ?",
                (rs, rowNum) -> rs.getBigDecimal("standard_cost"), productId);
        return costs.isEmpty() || costs.get(0) == null ? BigDecimal.ZERO : costs.get(0);
    }

    private ReorderSuggestionDto toDto(ReorderSuggestion suggestion) {
        WarehouseInfo warehouse = masterDataFacade.findWarehouse(suggestion.getWarehouseId()).orElse(null);
        ProductInfo product = masterDataFacade.findProduct(suggestion.getProductId()).orElse(null);
        SupplierInfo supplier = suggestion.getPreferredSupplierId() == null ? null
                : masterDataFacade.findSupplier(suggestion.getPreferredSupplierId()).orElse(null);
        String prNo = suggestion.getGeneratedPrId() == null ? null
                : jdbcTemplate.query("select pr_no from purchase_requisitions where id = ?",
                        (rs, rowNum) -> rs.getString("pr_no"), suggestion.getGeneratedPrId())
                .stream().findFirst().orElse(null);
        return new ReorderSuggestionDto(
                suggestion.getId(),
                suggestion.getWarehouseId(),
                warehouse == null ? null : warehouse.code(),
                warehouse == null ? null : warehouse.name(),
                suggestion.getProductId(),
                product == null ? null : product.sku(),
                product == null ? null : product.name(),
                product == null ? null : product.uomCode(),
                suggestion.getPreferredSupplierId(),
                supplier == null ? null : supplier.name(),
                suggestion.getAvailableQty(),
                suggestion.getIncomingPoQty(),
                suggestion.getMinStockLevel(),
                suggestion.getMaxStockLevel(),
                suggestion.getSuggestedQty(),
                suggestion.getStatus(),
                suggestion.getGeneratedPrId(),
                prNo,
                suggestion.getCreatedAt(),
                suggestion.getUpdatedAt());
    }

    private String key(UUID warehouseId, UUID productId) {
        return warehouseId + "|" + productId;
    }

    private BigDecimal scale(BigDecimal value) {
        return (value == null ? BigDecimal.ZERO : value).setScale(4, RoundingMode.HALF_UP);
    }

    private String truncate(String value, int max) {
        return value.length() <= max ? value : value.substring(0, max);
    }

    private record BalanceRow(UUID warehouseId, UUID productId, BigDecimal available,
                              BigDecimal minStockLevel, BigDecimal maxStockLevel,
                              UUID preferredSupplierId) {
    }
}
