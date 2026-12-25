package com.gnurt.erp.modules.inventory.application;

import com.gnurt.erp.modules.inventory.api.InventoryFacade;
import com.gnurt.erp.modules.inventory.api.dto.AdjustmentDtos.AdjustmentLineRequest;
import com.gnurt.erp.modules.inventory.api.dto.AdjustmentDtos.AdjustmentLineResponse;
import com.gnurt.erp.modules.inventory.api.dto.AdjustmentDtos.AdjustmentResponse;
import com.gnurt.erp.modules.inventory.api.dto.AdjustmentDtos.SaveAdjustmentRequest;
import com.gnurt.erp.modules.inventory.api.dto.InventoryFacadeDtos.InventoryMovementCommand;
import com.gnurt.erp.modules.inventory.api.dto.InventoryFacadeDtos.StockMovementResult;
import com.gnurt.erp.modules.inventory.api.event.StockAdjustmentApprovedEvent;
import com.gnurt.erp.modules.inventory.api.event.StockAdjustmentApprovedEvent.JournalInstruction;
import com.gnurt.erp.modules.inventory.domain.AdjustmentStatus;
import com.gnurt.erp.modules.inventory.domain.MovementType;
import com.gnurt.erp.modules.inventory.domain.StockAdjustment;
import com.gnurt.erp.modules.inventory.domain.StockAdjustmentLine;
import com.gnurt.erp.modules.inventory.domain.StockBalance;
import com.gnurt.erp.modules.inventory.infrastructure.StockAdjustmentRepository;
import com.gnurt.erp.modules.inventory.infrastructure.StockBalanceRepository;
import com.gnurt.erp.modules.masterdata.api.MasterDataDtosFacade.ProductInfo;
import com.gnurt.erp.modules.masterdata.api.MasterDataDtosFacade.WarehouseInfo;
import com.gnurt.erp.modules.masterdata.api.MasterDataFacade;
import com.gnurt.erp.modules.approvals.api.ApprovalEngineFacade;
import com.gnurt.erp.shared.audit.AuditLogEvent;
import com.gnurt.erp.shared.exception.AppException;
import com.gnurt.erp.shared.exception.ErrorCode;
import com.gnurt.erp.shared.sequence.DocumentSequenceService;
import com.gnurt.erp.shared.sequence.DocumentType;
import com.gnurt.erp.shared.web.PageResponse;
import jakarta.persistence.criteria.Predicate;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Stock count adjustments with approval workflow
 * (docs/design/issue-24-stock-transfers-adjustments-api.md §3).
 */
@Service
public class StockAdjustmentService {

    private static final String ACCOUNT_INVENTORY = "1200";
    private static final String ACCOUNT_ADJ_LOSS = "5020";
    private static final String ACCOUNT_ADJ_GAIN = "5030";

    private final StockAdjustmentRepository adjustmentRepository;
    private final StockBalanceRepository balanceRepository;
    private final InventoryFacade inventoryFacade;
    private final MasterDataFacade masterDataFacade;
    private final DocumentSequenceService documentSequenceService;
    private final ApplicationEventPublisher events;

    private final ApprovalEngineFacade approvalEngineFacade;

    public StockAdjustmentService(StockAdjustmentRepository adjustmentRepository,
                                  StockBalanceRepository balanceRepository,
                                  InventoryFacade inventoryFacade,
                                  MasterDataFacade masterDataFacade,
                                  DocumentSequenceService documentSequenceService,
                                  ApplicationEventPublisher events,
                                  ApprovalEngineFacade approvalEngineFacade) {
        this.adjustmentRepository = adjustmentRepository;
        this.balanceRepository = balanceRepository;
        this.inventoryFacade = inventoryFacade;
        this.masterDataFacade = masterDataFacade;
        this.documentSequenceService = documentSequenceService;
        this.events = events;
        this.approvalEngineFacade = approvalEngineFacade;
    }

    @Transactional(readOnly = true)
    public PageResponse<AdjustmentResponse> list(String search, AdjustmentStatus status, UUID warehouseId,
                                                 Pageable pageable) {
        Specification<StockAdjustment> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (search != null && !search.isBlank()) {
                predicates.add(cb.like(cb.lower(root.get("adjustmentNo")),
                        "%" + search.trim().toLowerCase(Locale.ROOT) + "%"));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (warehouseId != null) {
                predicates.add(cb.equal(root.get("warehouseId"), warehouseId));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        Page<StockAdjustment> page = adjustmentRepository.findAll(spec, pageable);
        return PageResponse.of(page, this::toResponse);
    }

    @Transactional(readOnly = true)
    public AdjustmentResponse get(UUID id) {
        return toResponse(findAdjustment(id));
    }

    @Transactional
    public AdjustmentResponse create(SaveAdjustmentRequest request) {
        validateRequest(request);
        String adjustmentNo = documentSequenceService.nextNumber(DocumentType.STOCK_ADJUSTMENT);
        StockAdjustment adjustment = new StockAdjustment(adjustmentNo, request.warehouseId(),
                request.adjustmentDate(), request.reason().trim());
        adjustment.replaceLines(buildLines(request.lines()));
        StockAdjustment saved = adjustmentRepository.save(adjustment);
        events.publishEvent(AuditLogEvent.of("STOCK_ADJUSTMENT_CREATE", "STOCK_ADJUSTMENT", saved.getId(),
                saved.getAdjustmentNo(), null, snapshot(saved)));
        return toResponse(saved);
    }

    @Transactional
    public AdjustmentResponse update(UUID id, SaveAdjustmentRequest request) {
        StockAdjustment adjustment = findAdjustment(id);
        if (!adjustment.getStatus().canEdit()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Only DRAFT adjustments can be edited (current status " + adjustment.getStatus() + ")");
        }
        validateRequest(request);
        Map<String, Object> before = snapshot(adjustment);
        adjustment.update(request.warehouseId(), request.adjustmentDate(), request.reason());
        adjustment.replaceLines(buildLines(request.lines()));
        adjustmentRepository.saveAndFlush(adjustment);
        events.publishEvent(AuditLogEvent.of("STOCK_ADJUSTMENT_UPDATE", "STOCK_ADJUSTMENT", adjustment.getId(),
                adjustment.getAdjustmentNo(), before, snapshot(adjustment)));
        return toResponse(adjustment);
    }

    /** Snapshots the system quantity per line and moves the document to PENDING_APPROVAL. */
    @Transactional
    public AdjustmentResponse submit(UUID id) {
        StockAdjustment adjustment = findAdjustment(id);
        adjustment.getLines().forEach(line -> {
            BigDecimal onHand = balanceRepository
                    .findByWarehouseIdAndProductId(adjustment.getWarehouseId(), line.getProductId())
                    .map(StockBalance::getOnHandQty)
                    .orElse(BigDecimal.ZERO);
            line.recordSystemQty(onHand);
        });
        adjustment.submit();
        adjustmentRepository.saveAndFlush(adjustment);
        approvalEngineFacade.initiate("STOCK_ADJUSTMENT", adjustment.getId(),
                adjustment.getAdjustmentNo(), BigDecimal.ZERO);
        events.publishEvent(AuditLogEvent.of("STOCK_ADJUSTMENT_SUBMIT", "STOCK_ADJUSTMENT", adjustment.getId(),
                adjustment.getAdjustmentNo(), null, snapshot(adjustment)));
        return toResponse(adjustment);
    }

    /**
     * Approves the adjustment, posts the stock movements (ADJ_IN at current MAC for surplus,
     * ADJ_OUT at current MAC for shortage) and emits the GL instruction for accounting.
     */
    @Transactional
    public AdjustmentResponse approve(UUID id, UUID approverId) {
        StockAdjustment adjustment = findAdjustment(id);
        if (!adjustment.getStatus().canApprove()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Cannot approve a stock adjustment in status " + adjustment.getStatus());
        }

        var movementDate = adjustment.getAdjustmentDate().atStartOfDay(ZoneOffset.UTC).toInstant();
        BigDecimal shortageValue = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        BigDecimal surplusValue = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);

        List<StockAdjustmentLine> sortedLines = adjustment.getLines().stream()
                .sorted(Comparator.comparing(StockAdjustmentLine::getProductId))
                .toList();

        for (StockAdjustmentLine line : sortedLines) {
            BigDecimal variance = line.getVarianceQty();
            if (variance.signum() == 0) {
                continue;
            }
            BigDecimal currentMac = balanceRepository
                    .findByWarehouseIdAndProductId(adjustment.getWarehouseId(), line.getProductId())
                    .map(StockBalance::getMovingAvgCost)
                    .orElse(BigDecimal.ZERO);

            if (variance.signum() > 0) {
                StockMovementResult result = inventoryFacade.receive(new InventoryMovementCommand(
                        adjustment.getWarehouseId(), line.getProductId(), variance, currentMac,
                        MovementType.ADJ_IN, "STOCK_ADJUSTMENT", adjustment.getId(), adjustment.getAdjustmentNo(),
                        movementDate, adjustment.getReason()));
                line.stampUnitCost(result.unitCost());
                surplusValue = surplusValue.add(result.totalCost());
            } else {
                StockMovementResult result = inventoryFacade.issue(new InventoryMovementCommand(
                        adjustment.getWarehouseId(), line.getProductId(), variance.abs(), null,
                        MovementType.ADJ_OUT, "STOCK_ADJUSTMENT", adjustment.getId(), adjustment.getAdjustmentNo(),
                        movementDate, adjustment.getReason()));
                line.stampUnitCost(result.unitCost());
                shortageValue = shortageValue.add(result.totalCost());
            }
        }

        adjustment.approve(approverId);
        adjustmentRepository.saveAndFlush(adjustment);

        // GL posting instruction (docs/02-business-flows.md §3 posting matrix):
        // shortage DR 5020 Inventory Adjustment Loss / CR 1200 Inventory
        // surplus  DR 1200 Inventory / CR 5030 Inventory Adjustment Gain
        List<JournalInstruction> instructions = new ArrayList<>();
        if (shortageValue.signum() > 0) {
            instructions.add(new JournalInstruction(ACCOUNT_ADJ_LOSS, shortageValue, BigDecimal.ZERO));
            instructions.add(new JournalInstruction(ACCOUNT_INVENTORY, BigDecimal.ZERO, shortageValue));
        }
        if (surplusValue.signum() > 0) {
            instructions.add(new JournalInstruction(ACCOUNT_INVENTORY, surplusValue, BigDecimal.ZERO));
            instructions.add(new JournalInstruction(ACCOUNT_ADJ_GAIN, BigDecimal.ZERO, surplusValue));
        }
        if (!instructions.isEmpty()) {
            events.publishEvent(new StockAdjustmentApprovedEvent(adjustment.getId(),
                    adjustment.getAdjustmentNo(), adjustment.getWarehouseId(),
                    adjustment.getAdjustmentDate(), instructions));
        }
        events.publishEvent(AuditLogEvent.of("STOCK_ADJUSTMENT_APPROVE", "STOCK_ADJUSTMENT", adjustment.getId(),
                adjustment.getAdjustmentNo(), null, snapshot(adjustment)));
        return toResponse(adjustment);
    }

    @Transactional
    public AdjustmentResponse reject(UUID id, String reason) {
        StockAdjustment adjustment = findAdjustment(id);
        Map<String, Object> before = snapshot(adjustment);
        adjustment.reject(reason);
        adjustmentRepository.saveAndFlush(adjustment);
        events.publishEvent(AuditLogEvent.of("STOCK_ADJUSTMENT_REJECT", "STOCK_ADJUSTMENT", adjustment.getId(),
                adjustment.getAdjustmentNo(), before, snapshot(adjustment)));
        return toResponse(adjustment);
    }

    @Transactional
    public AdjustmentResponse cancel(UUID id) {
        StockAdjustment adjustment = findAdjustment(id);
        adjustment.cancel();
        adjustmentRepository.saveAndFlush(adjustment);
        events.publishEvent(AuditLogEvent.of("STOCK_ADJUSTMENT_CANCEL", "STOCK_ADJUSTMENT", adjustment.getId(),
                adjustment.getAdjustmentNo(), null, snapshot(adjustment)));
        return toResponse(adjustment);
    }

    // ---------------------------------------------------------------- helpers

    private StockAdjustment findAdjustment(UUID id) {
        return adjustmentRepository.findWithLinesById(id)
                .orElseThrow(() -> new AppException(ErrorCode.RESOURCE_NOT_FOUND,
                        "Stock adjustment not found: " + id));
    }

    private void validateRequest(SaveAdjustmentRequest request) {
        if (request.reason() == null || request.reason().isBlank()) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "A reason is required for a stock adjustment",
                    List.of(new AppException.FieldIssue("reason", "Reason must not be blank")));
        }
        if (masterDataFacade.findWarehouse(request.warehouseId()).isEmpty()) {
            throw new AppException(ErrorCode.RESOURCE_NOT_FOUND, "Warehouse not found: " + request.warehouseId());
        }
        Set<UUID> seen = new HashSet<>();
        for (AdjustmentLineRequest line : request.lines()) {
            if (!seen.add(line.productId())) {
                throw new AppException(ErrorCode.VALIDATION_ERROR, "Duplicate product in adjustment lines",
                        List.of(new AppException.FieldIssue("lines", "Each product may appear only once")));
            }
            if (line.countedQty() == null || line.countedQty().signum() < 0) {
                throw new AppException(ErrorCode.VALIDATION_ERROR, "Counted quantity must be >= 0",
                        List.of(new AppException.FieldIssue("lines.countedQty", "Counted quantity must be >= 0")));
            }
            if (masterDataFacade.findProduct(line.productId()).isEmpty()) {
                throw new AppException(ErrorCode.RESOURCE_NOT_FOUND, "Product not found: " + line.productId());
            }
        }
    }

    private List<StockAdjustmentLine> buildLines(List<AdjustmentLineRequest> requests) {
        List<StockAdjustmentLine> lines = new ArrayList<>();
        for (AdjustmentLineRequest request : requests) {
            lines.add(new StockAdjustmentLine(request.productId(),
                    request.countedQty().setScale(4, RoundingMode.HALF_UP)));
        }
        return lines;
    }

    private AdjustmentResponse toResponse(StockAdjustment adjustment) {
        WarehouseInfo warehouse = masterDataFacade.findWarehouse(adjustment.getWarehouseId()).orElse(null);
        Set<UUID> productIds = new HashSet<>();
        adjustment.getLines().forEach(line -> productIds.add(line.getProductId()));
        Map<UUID, ProductInfo> products = masterDataFacade.findProducts(productIds);
        boolean showCost = CostVisibility.canReadCost();

        List<AdjustmentLineResponse> lines = adjustment.getLines().stream()
                .map(line -> {
                    ProductInfo product = products.get(line.getProductId());
                    BigDecimal unitCost = showCost && line.getUnitCost() != null
                            && line.getUnitCost().signum() > 0 ? line.getUnitCost() : null;
                    return new AdjustmentLineResponse(line.getProductId(),
                            product != null ? product.sku() : null,
                            product != null ? product.name() : null,
                            line.getSystemQty(), line.getCountedQty(), line.getVarianceQty(), unitCost);
                })
                .toList();

        return new AdjustmentResponse(adjustment.getId(), adjustment.getAdjustmentNo(),
                adjustment.getWarehouseId(), warehouse != null ? warehouse.code() : null,
                adjustment.getAdjustmentDate(), adjustment.getReason(), adjustment.getStatus().name(),
                adjustment.getApprovedBy(), adjustment.getApprovedAt(), adjustment.getVersion(), lines);
    }

    private Map<String, Object> snapshot(StockAdjustment adjustment) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("adjustmentNo", adjustment.getAdjustmentNo());
        snapshot.put("warehouseId", adjustment.getWarehouseId());
        snapshot.put("status", adjustment.getStatus().name());
        snapshot.put("reason", adjustment.getReason());
        snapshot.put("lineCount", adjustment.getLines().size());
        return snapshot;
    }
}
