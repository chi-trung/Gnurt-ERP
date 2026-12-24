package com.gnurt.erp.modules.inventory.application;

import com.gnurt.erp.modules.inventory.api.InventoryFacade;
import com.gnurt.erp.modules.inventory.api.dto.InventoryFacadeDtos.TransferStockCommand;
import com.gnurt.erp.modules.inventory.api.dto.InventoryFacadeDtos.TransferStockResult;
import com.gnurt.erp.modules.inventory.api.dto.TransferDtos.SaveTransferRequest;
import com.gnurt.erp.modules.inventory.api.dto.TransferDtos.TransferLineRequest;
import com.gnurt.erp.modules.inventory.api.dto.TransferDtos.TransferLineResponse;
import com.gnurt.erp.modules.inventory.api.dto.TransferDtos.TransferResponse;
import com.gnurt.erp.modules.inventory.domain.StockTransfer;
import com.gnurt.erp.modules.inventory.domain.StockTransferLine;
import com.gnurt.erp.modules.inventory.domain.TransferStatus;
import com.gnurt.erp.modules.inventory.infrastructure.StockTransferRepository;
import com.gnurt.erp.modules.masterdata.api.MasterDataDtosFacade.ProductInfo;
import com.gnurt.erp.modules.masterdata.api.MasterDataDtosFacade.WarehouseInfo;
import com.gnurt.erp.modules.masterdata.api.MasterDataFacade;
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
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Inter-warehouse stock transfers (docs/design/issue-24-stock-transfers-adjustments-api.md).
 */
@Service
public class StockTransferService {

    private final StockTransferRepository transferRepository;
    private final InventoryFacade inventoryFacade;
    private final MasterDataFacade masterDataFacade;
    private final DocumentSequenceService documentSequenceService;
    private final ApplicationEventPublisher events;

    public StockTransferService(StockTransferRepository transferRepository,
                                InventoryFacade inventoryFacade,
                                MasterDataFacade masterDataFacade,
                                DocumentSequenceService documentSequenceService,
                                ApplicationEventPublisher events) {
        this.transferRepository = transferRepository;
        this.inventoryFacade = inventoryFacade;
        this.masterDataFacade = masterDataFacade;
        this.documentSequenceService = documentSequenceService;
        this.events = events;
    }

    @Transactional(readOnly = true)
    public PageResponse<TransferResponse> list(String search, TransferStatus status, UUID warehouseId,
                                               Pageable pageable) {
        Specification<StockTransfer> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (search != null && !search.isBlank()) {
                predicates.add(cb.like(cb.lower(root.get("transferNo")),
                        "%" + search.trim().toLowerCase(Locale.ROOT) + "%"));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (warehouseId != null) {
                predicates.add(cb.or(cb.equal(root.get("fromWarehouseId"), warehouseId),
                        cb.equal(root.get("toWarehouseId"), warehouseId)));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        Page<StockTransfer> page = transferRepository.findAll(spec, pageable);
        return PageResponse.of(page, this::toResponse);
    }

    @Transactional(readOnly = true)
    public TransferResponse get(UUID id) {
        return toResponse(findTransfer(id));
    }

    @Transactional
    public TransferResponse create(SaveTransferRequest request) {
        validateLines(request);
        String transferNo = documentSequenceService.nextNumber(DocumentType.STOCK_TRANSFER);
        StockTransfer transfer = new StockTransfer(transferNo, request.fromWarehouseId(),
                request.toWarehouseId(), request.transferDate(), request.notes());
        transfer.replaceLines(buildLines(request.lines()));
        StockTransfer saved = transferRepository.save(transfer);
        events.publishEvent(AuditLogEvent.of("STOCK_TRANSFER_CREATE", "STOCK_TRANSFER", saved.getId(),
                saved.getTransferNo(), null, snapshot(saved)));
        return toResponse(saved);
    }

    @Transactional
    public TransferResponse update(UUID id, SaveTransferRequest request) {
        StockTransfer transfer = findTransfer(id);
        if (!transfer.getStatus().canEdit()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Only DRAFT transfers can be edited (current status " + transfer.getStatus() + ")");
        }
        validateLines(request);
        Map<String, Object> before = snapshot(transfer);
        transfer.update(request.fromWarehouseId(), request.toWarehouseId(), request.transferDate(),
                request.notes());
        if (transfer.getFromWarehouseId().equals(transfer.getToWarehouseId())) {
            throw new AppException(ErrorCode.VALIDATION_ERROR,
                    "Source and destination warehouses must be different");
        }
        transfer.replaceLines(buildLines(request.lines()));
        transferRepository.saveAndFlush(transfer);
        events.publishEvent(AuditLogEvent.of("STOCK_TRANSFER_UPDATE", "STOCK_TRANSFER", transfer.getId(),
                transfer.getTransferNo(), before, snapshot(transfer)));
        return toResponse(transfer);
    }

    /**
     * Completes the transfer inside one transaction: TRANSFER_OUT from source at source MAC and
     * TRANSFER_IN into destination at the same cost; total inventory value is unchanged.
     */
    @Transactional
    public TransferResponse complete(UUID id) {
        StockTransfer transfer = findTransfer(id);
        if (!transfer.getStatus().canComplete()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Cannot complete a transfer in status " + transfer.getStatus());
        }
        if (transfer.getLines().isEmpty()) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "A transfer needs at least one line");
        }

        List<StockTransferLine> sortedLines = transfer.getLines().stream()
                .sorted(java.util.Comparator.comparing(StockTransferLine::getProductId))
                .toList();
        var movementDate = transfer.getTransferDate().atStartOfDay(ZoneOffset.UTC).toInstant();

        for (StockTransferLine line : sortedLines) {
            TransferStockResult result = inventoryFacade.transfer(new TransferStockCommand(
                    transfer.getFromWarehouseId(), transfer.getToWarehouseId(), line.getProductId(),
                    line.getQty(), "STOCK_TRANSFER", transfer.getId(), transfer.getTransferNo(),
                    movementDate, transfer.getNotes()));
            line.stampUnitCost(result.unitCost());
        }

        transfer.complete();
        transferRepository.saveAndFlush(transfer);
        events.publishEvent(AuditLogEvent.of("STOCK_TRANSFER_COMPLETE", "STOCK_TRANSFER", transfer.getId(),
                transfer.getTransferNo(), null, snapshot(transfer)));
        return toResponse(transfer);
    }

    @Transactional
    public TransferResponse cancel(UUID id) {
        StockTransfer transfer = findTransfer(id);
        transfer.cancel();
        transferRepository.saveAndFlush(transfer);
        events.publishEvent(AuditLogEvent.of("STOCK_TRANSFER_CANCEL", "STOCK_TRANSFER", transfer.getId(),
                transfer.getTransferNo(), null, snapshot(transfer)));
        return toResponse(transfer);
    }

    // ---------------------------------------------------------------- helpers

    private StockTransfer findTransfer(UUID id) {
        return transferRepository.findWithLinesById(id)
                .orElseThrow(() -> new AppException(ErrorCode.RESOURCE_NOT_FOUND, "Stock transfer not found: " + id));
    }

    private void validateLines(SaveTransferRequest request) {
        if (request.fromWarehouseId() != null && request.fromWarehouseId().equals(request.toWarehouseId())) {
            throw new AppException(ErrorCode.VALIDATION_ERROR,
                    "Source and destination warehouses must be different",
                    List.of(new AppException.FieldIssue("toWarehouseId",
                            "Destination warehouse must differ from the source warehouse")));
        }
        if (masterDataFacade.findWarehouse(request.fromWarehouseId()).isEmpty()) {
            throw new AppException(ErrorCode.RESOURCE_NOT_FOUND, "Warehouse not found: " + request.fromWarehouseId());
        }
        if (masterDataFacade.findWarehouse(request.toWarehouseId()).isEmpty()) {
            throw new AppException(ErrorCode.RESOURCE_NOT_FOUND, "Warehouse not found: " + request.toWarehouseId());
        }
        Set<UUID> seen = new HashSet<>();
        for (TransferLineRequest line : request.lines()) {
            if (!seen.add(line.productId())) {
                throw new AppException(ErrorCode.VALIDATION_ERROR, "Duplicate product in transfer lines",
                        List.of(new AppException.FieldIssue("lines", "Each product may appear only once")));
            }
            if (line.qty() == null || line.qty().signum() <= 0) {
                throw new AppException(ErrorCode.VALIDATION_ERROR, "Transfer quantity must be greater than zero",
                        List.of(new AppException.FieldIssue("lines.qty", "Quantity must be > 0")));
            }
            if (masterDataFacade.findProduct(line.productId()).isEmpty()) {
                throw new AppException(ErrorCode.RESOURCE_NOT_FOUND, "Product not found: " + line.productId());
            }
        }
    }

    private List<StockTransferLine> buildLines(List<TransferLineRequest> requests) {
        List<StockTransferLine> lines = new ArrayList<>();
        for (TransferLineRequest request : requests) {
            lines.add(new StockTransferLine(request.productId(),
                    request.qty().setScale(4, RoundingMode.HALF_UP)));
        }
        return lines;
    }

    private TransferResponse toResponse(StockTransfer transfer) {
        Set<UUID> warehouseIds = Set.of(transfer.getFromWarehouseId(), transfer.getToWarehouseId());
        Map<UUID, WarehouseInfo> warehouses = masterDataFacade.findWarehouses(warehouseIds);
        Set<UUID> productIds = new HashSet<>();
        transfer.getLines().forEach(line -> productIds.add(line.getProductId()));
        Map<UUID, ProductInfo> products = masterDataFacade.findProducts(productIds);
        boolean showCost = CostVisibility.canReadCost();

        List<TransferLineResponse> lines = transfer.getLines().stream()
                .map(line -> {
                    ProductInfo product = products.get(line.getProductId());
                    BigDecimal unitCost = showCost && line.getUnitCost() != null
                            && line.getUnitCost().signum() > 0 ? line.getUnitCost() : null;
                    return new TransferLineResponse(line.getProductId(),
                            product != null ? product.sku() : null,
                            product != null ? product.name() : null,
                            line.getQty(), unitCost);
                })
                .toList();

        WarehouseInfo from = warehouses.get(transfer.getFromWarehouseId());
        WarehouseInfo to = warehouses.get(transfer.getToWarehouseId());
        return new TransferResponse(transfer.getId(), transfer.getTransferNo(),
                transfer.getFromWarehouseId(), from != null ? from.code() : null,
                transfer.getToWarehouseId(), to != null ? to.code() : null,
                transfer.getTransferDate(), transfer.getStatus().name(), transfer.getNotes(),
                transfer.getVersion(), lines);
    }

    private Map<String, Object> snapshot(StockTransfer transfer) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("transferNo", transfer.getTransferNo());
        snapshot.put("fromWarehouseId", transfer.getFromWarehouseId());
        snapshot.put("toWarehouseId", transfer.getToWarehouseId());
        snapshot.put("transferDate", transfer.getTransferDate() == null ? null : transfer.getTransferDate().toString());
        snapshot.put("status", transfer.getStatus().name());
        snapshot.put("lineCount", transfer.getLines().size());
        return snapshot;
    }
}
