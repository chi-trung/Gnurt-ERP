package com.gnurt.erp.modules.purchasing.application;

import com.gnurt.erp.modules.accounting.api.AccountingFacade;
import com.gnurt.erp.modules.accounting.api.dto.AccountingFacadeDtos.JournalEntryCommand;
import com.gnurt.erp.modules.accounting.api.dto.AccountingFacadeDtos.JournalLineCommand;
import com.gnurt.erp.modules.accounting.domain.JournalSourceType;
import com.gnurt.erp.modules.inventory.api.InventoryFacade;
import com.gnurt.erp.modules.inventory.api.dto.InventoryFacadeDtos.InventoryMovementCommand;
import com.gnurt.erp.modules.inventory.domain.MovementType;
import com.gnurt.erp.modules.masterdata.api.MasterDataDtosFacade.ProductInfo;
import com.gnurt.erp.modules.masterdata.api.MasterDataDtosFacade.SupplierInfo;
import com.gnurt.erp.modules.masterdata.api.MasterDataDtosFacade.WarehouseInfo;
import com.gnurt.erp.modules.masterdata.api.MasterDataFacade;
import com.gnurt.erp.modules.purchasing.api.dto.GrnDtos.GrnLineRequest;
import com.gnurt.erp.modules.purchasing.api.dto.GrnDtos.GrnLineResponse;
import com.gnurt.erp.modules.purchasing.api.dto.GrnDtos.GrnResponse;
import com.gnurt.erp.modules.purchasing.api.dto.GrnDtos.SaveGrnRequest;
import com.gnurt.erp.modules.purchasing.domain.GoodsReceiptNote;
import com.gnurt.erp.modules.purchasing.domain.GoodsReceiptNoteLine;
import com.gnurt.erp.modules.purchasing.domain.GrnStatus;
import com.gnurt.erp.modules.purchasing.domain.PoStatus;
import com.gnurt.erp.modules.purchasing.domain.PurchaseOrder;
import com.gnurt.erp.modules.purchasing.domain.PurchaseOrderLine;
import com.gnurt.erp.modules.purchasing.infrastructure.GoodsReceiptNoteRepository;
import com.gnurt.erp.modules.purchasing.infrastructure.PurchaseOrderRepository;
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
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Goods Receipt Notes: confirm against an approved PO, increasing stock at the PO unit cost
 * (Moving Average Cost) and posting DR 1200 Inventory / CR 2020 GRNI Clearing
 * (docs/design/issue-25-grn-supplier-bill-api.md).
 */
@Service
public class GoodsReceiptNoteService {

    private static final String ACCOUNT_INVENTORY = "1200";
    private static final String ACCOUNT_GRNI = "2020";

    private final GoodsReceiptNoteRepository grnRepository;
    private final PurchaseOrderRepository orderRepository;
    private final InventoryFacade inventoryFacade;
    private final AccountingFacade accountingFacade;
    private final MasterDataFacade masterDataFacade;
    private final DocumentSequenceService documentSequenceService;
    private final ApplicationEventPublisher events;

    public GoodsReceiptNoteService(GoodsReceiptNoteRepository grnRepository,
                                   PurchaseOrderRepository orderRepository,
                                   InventoryFacade inventoryFacade,
                                   AccountingFacade accountingFacade,
                                   MasterDataFacade masterDataFacade,
                                   DocumentSequenceService documentSequenceService,
                                   ApplicationEventPublisher events) {
        this.grnRepository = grnRepository;
        this.orderRepository = orderRepository;
        this.inventoryFacade = inventoryFacade;
        this.accountingFacade = accountingFacade;
        this.masterDataFacade = masterDataFacade;
        this.documentSequenceService = documentSequenceService;
        this.events = events;
    }

    @Transactional(readOnly = true)
    public PageResponse<GrnResponse> list(String search, GrnStatus status, UUID poId, Pageable pageable) {
        Specification<GoodsReceiptNote> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (search != null && !search.isBlank()) {
                predicates.add(cb.like(cb.lower(root.get("grnNo")),
                        "%" + search.trim().toLowerCase(Locale.ROOT) + "%"));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (poId != null) {
                predicates.add(cb.equal(root.get("poId"), poId));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        Page<GoodsReceiptNote> page = grnRepository.findAll(spec, pageable);
        return PageResponse.of(page, this::toResponse);
    }

    @Transactional(readOnly = true)
    public GrnResponse get(UUID id) {
        return toResponse(findGrn(id));
    }

    @Transactional
    public GrnResponse create(SaveGrnRequest request, UUID actorId) {
        PurchaseOrder order = orderRepository.findWithLinesById(request.poId())
                .orElseThrow(() -> new AppException(ErrorCode.RESOURCE_NOT_FOUND,
                        "Purchase order not found: " + request.poId()));
        if (order.getStatus() != PoStatus.APPROVED && order.getStatus() != PoStatus.PARTIALLY_RECEIVED) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Goods can only be received against an APPROVED or PARTIALLY_RECEIVED purchase order (status "
                            + order.getStatus() + ")");
        }
        List<GoodsReceiptNoteLine> lines = buildLines(order, request.lines());

        GoodsReceiptNote grn = new GoodsReceiptNote(
                documentSequenceService.nextNumber(DocumentType.GOODS_RECEIPT_NOTE),
                order.getId(), order.getSupplierId(), order.getWarehouseId(),
                request.receiptDate(), request.notes());
        grn.replaceLines(lines);
        GoodsReceiptNote saved = grnRepository.save(grn);
        events.publishEvent(AuditLogEvent.of("GRN_CREATE", "GRN", saved.getId(), saved.getGrnNo(),
                null, snapshot(saved)));
        return toResponse(saved);
    }

    @Transactional
    public GrnResponse update(UUID id, SaveGrnRequest request) {
        GoodsReceiptNote grn = findGrn(id);
        if (!grn.getStatus().canEdit()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Goods receipt note can only be edited in DRAFT (status " + grn.getStatus() + ")");
        }
        PurchaseOrder order = orderRepository.findWithLinesById(grn.getPoId())
                .orElseThrow(() -> new AppException(ErrorCode.RESOURCE_NOT_FOUND,
                        "Purchase order not found: " + grn.getPoId()));
        List<GoodsReceiptNoteLine> lines = buildLines(order, request.lines());
        grn.update(request.receiptDate(), request.notes());
        grn.replaceLines(List.of());
        grnRepository.saveAndFlush(grn);
        grn.replaceLines(lines);
        grnRepository.saveAndFlush(grn);
        events.publishEvent(AuditLogEvent.of("GRN_UPDATE", "GRN", grn.getId(), grn.getGrnNo(),
                null, snapshot(grn)));
        return toResponse(grn);
    }

    /**
     * Confirms the receipt atomically: stock IN at the PO unit cost (MAC recalculated by the
     * inventory facade), PO received quantities / status updated, and the GRNI clearing journal
     * entry posted through the accounting facade.
     */
    @Transactional
    public GrnResponse confirm(UUID id, UUID actorId) {
        GoodsReceiptNote grn = findGrn(id);
        if (!grn.getStatus().canConfirm()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Cannot confirm a goods receipt note in status " + grn.getStatus());
        }
        PurchaseOrder order = orderRepository.findWithLinesById(grn.getPoId())
                .orElseThrow(() -> new AppException(ErrorCode.RESOURCE_NOT_FOUND,
                        "Purchase order not found: " + grn.getPoId()));
        if (order.getStatus() != PoStatus.APPROVED && order.getStatus() != PoStatus.PARTIALLY_RECEIVED) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Cannot receive goods for a purchase order in status " + order.getStatus());
        }

        Map<UUID, PurchaseOrderLine> poLines = new HashMap<>();
        order.getLines().forEach(line -> poLines.put(line.getId(), line));

        List<GoodsReceiptNoteLine> sortedLines = grn.getLines().stream()
                .sorted(Comparator.comparing(GoodsReceiptNoteLine::getProductId))
                .toList();

        var movementDate = grn.getReceiptDate().atStartOfDay(ZoneOffset.UTC).toInstant();
        BigDecimal totalCost = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);

        for (GoodsReceiptNoteLine line : sortedLines) {
            PurchaseOrderLine poLine = poLines.get(line.getPoLineId());
            if (poLine == null) {
                throw new AppException(ErrorCode.VALIDATION_ERROR,
                        "PO line does not belong to purchase order " + order.getPoNo());
            }
            BigDecimal remaining = poLine.remainingQty();
            if (line.getReceivedQty().compareTo(remaining) > 0) {
                throw new AppException(ErrorCode.OVER_RECEIVING_NOT_ALLOWED,
                        "Received quantity " + line.getReceivedQty().toPlainString()
                                + " exceeds remaining PO quantity " + remaining.toPlainString()
                                + " for " + order.getPoNo());
            }
            inventoryFacade.receive(new InventoryMovementCommand(
                    grn.getWarehouseId(), line.getProductId(), line.getReceivedQty(),
                    poLine.getUnitPrice(), MovementType.IN, "GRN", grn.getId(), grn.getGrnNo(),
                    movementDate, grn.getNotes()));
            line.stampUnitCost(poLine.getUnitPrice());
            totalCost = totalCost.add(line.getReceivedQty().multiply(poLine.getUnitPrice()));
            poLine.registerReceipt(line.getReceivedQty());
        }

        order.refreshReceiptStatus();
        orderRepository.saveAndFlush(order);

        if (totalCost.signum() > 0) {
            accountingFacade.postEntry(new JournalEntryCommand(
                    grn.getReceiptDate(),
                    "Goods receipt " + grn.getGrnNo() + " for " + order.getPoNo(),
                    JournalSourceType.GRN, grn.getId(), grn.getGrnNo(),
                    List.of(new JournalLineCommand(ACCOUNT_INVENTORY, null, null, totalCost, BigDecimal.ZERO,
                                    "Inventory received"),
                            new JournalLineCommand(ACCOUNT_GRNI, null, null, BigDecimal.ZERO, totalCost,
                                    "GRNI clearing"))));
        }

        grn.confirm(actorId);
        grnRepository.saveAndFlush(grn);
        events.publishEvent(AuditLogEvent.of("GRN_CONFIRM", "GRN", grn.getId(), grn.getGrnNo(),
                null, snapshot(grn)));
        return toResponse(grn);
    }

    @Transactional
    public GrnResponse cancel(UUID id) {
        GoodsReceiptNote grn = findGrn(id);
        grn.cancel();
        grnRepository.saveAndFlush(grn);
        events.publishEvent(AuditLogEvent.of("GRN_CANCEL", "GRN", grn.getId(), grn.getGrnNo(),
                null, snapshot(grn)));
        return toResponse(grn);
    }

    // ---------------------------------------------------------------- helpers

    private GoodsReceiptNote findGrn(UUID id) {
        return grnRepository.findWithLinesById(id)
                .orElseThrow(() -> new AppException(ErrorCode.RESOURCE_NOT_FOUND,
                        "Goods receipt note not found: " + id));
    }

    private List<GoodsReceiptNoteLine> buildLines(PurchaseOrder order, List<GrnLineRequest> requests) {
        Map<UUID, PurchaseOrderLine> poLines = new HashMap<>();
        order.getLines().forEach(line -> poLines.put(line.getId(), line));

        Set<UUID> seen = new HashSet<>();
        List<GoodsReceiptNoteLine> lines = new ArrayList<>();
        for (GrnLineRequest request : requests) {
            if (!seen.add(request.poLineId())) {
                throw new AppException(ErrorCode.VALIDATION_ERROR, "Duplicate PO line in goods receipt",
                        List.of(new AppException.FieldIssue("lines", "Each PO line may appear only once")));
            }
            PurchaseOrderLine poLine = poLines.get(request.poLineId());
            if (poLine == null) {
                throw new AppException(ErrorCode.VALIDATION_ERROR,
                        "PO line does not belong to purchase order " + order.getPoNo(),
                        List.of(new AppException.FieldIssue("poLineId", "Unknown PO line")));
            }
            BigDecimal remaining = poLine.remainingQty();
            if (request.receivedQty().compareTo(remaining) > 0) {
                throw new AppException(ErrorCode.OVER_RECEIVING_NOT_ALLOWED,
                        "Received quantity " + request.receivedQty().toPlainString()
                                + " exceeds remaining PO quantity " + remaining.toPlainString()
                                + " for " + order.getPoNo());
            }
            lines.add(new GoodsReceiptNoteLine(poLine.getId(), poLine.getProductId(),
                    request.receivedQty(), poLine.getUnitPrice()));
        }
        return lines;
    }

    private GrnResponse toResponse(GoodsReceiptNote grn) {
        String poNo = orderRepository.findById(grn.getPoId()).map(PurchaseOrder::getPoNo).orElse(null);
        SupplierInfo supplier = masterDataFacade.findSupplier(grn.getSupplierId()).orElse(null);
        WarehouseInfo warehouse = masterDataFacade.findWarehouse(grn.getWarehouseId()).orElse(null);
        Set<UUID> productIds = new HashSet<>();
        grn.getLines().forEach(line -> productIds.add(line.getProductId()));
        Map<UUID, ProductInfo> products = masterDataFacade.findProducts(productIds);

        List<GrnLineResponse> lines = grn.getLines().stream()
                .map(line -> {
                    ProductInfo product = products.get(line.getProductId());
                    return new GrnLineResponse(line.getId(), line.getPoLineId(), line.getProductId(),
                            product != null ? product.sku() : null,
                            product != null ? product.name() : null,
                            line.getReceivedQty(), line.getUnitCost());
                })
                .toList();

        return new GrnResponse(grn.getId(), grn.getGrnNo(), grn.getPoId(), poNo,
                grn.getSupplierId(), supplier != null ? supplier.name() : null,
                grn.getWarehouseId(), warehouse != null ? warehouse.code() : null,
                grn.getReceiptDate(), grn.getStatus().name(), grn.getNotes(),
                grn.getConfirmedBy(), grn.getConfirmedAt(), grn.getVersion(), lines);
    }

    private Map<String, Object> snapshot(GoodsReceiptNote grn) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("grnNo", grn.getGrnNo());
        snapshot.put("poId", grn.getPoId());
        snapshot.put("status", grn.getStatus().name());
        snapshot.put("receiptDate", grn.getReceiptDate() == null ? null : grn.getReceiptDate().toString());
        snapshot.put("totalCost", grn.totalCost().toPlainString());
        return snapshot;
    }
}
