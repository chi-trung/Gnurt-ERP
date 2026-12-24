package com.gnurt.erp.modules.sales.application;

import com.gnurt.erp.modules.accounting.api.AccountingFacade;
import com.gnurt.erp.modules.accounting.api.dto.AccountingFacadeDtos.JournalEntryCommand;
import com.gnurt.erp.modules.accounting.api.dto.AccountingFacadeDtos.JournalLineCommand;
import com.gnurt.erp.modules.accounting.domain.JournalSourceType;
import com.gnurt.erp.modules.inventory.api.InventoryFacade;
import com.gnurt.erp.modules.inventory.api.dto.InventoryFacadeDtos.InventoryMovementCommand;
import com.gnurt.erp.modules.inventory.domain.MovementType;
import com.gnurt.erp.modules.masterdata.api.MasterDataDtosFacade.CustomerInfo;
import com.gnurt.erp.modules.masterdata.api.MasterDataDtosFacade.ProductInfo;
import com.gnurt.erp.modules.masterdata.api.MasterDataDtosFacade.WarehouseInfo;
import com.gnurt.erp.modules.masterdata.api.MasterDataFacade;
import com.gnurt.erp.modules.sales.api.dto.SalesDocsDtos.ReturnLineRequest;
import com.gnurt.erp.modules.sales.api.dto.SalesDocsDtos.ReturnLineResponse;
import com.gnurt.erp.modules.sales.api.dto.SalesDocsDtos.SalesReturnResponse;
import com.gnurt.erp.modules.sales.api.dto.SalesDocsDtos.SaveReturnRequest;
import com.gnurt.erp.modules.sales.domain.DeliveryOrder;
import com.gnurt.erp.modules.sales.domain.DeliveryOrderLine;
import com.gnurt.erp.modules.sales.domain.DeliveryOrderStatus;
import com.gnurt.erp.modules.sales.domain.SalesReturn;
import com.gnurt.erp.modules.sales.domain.SalesReturnLine;
import com.gnurt.erp.modules.sales.domain.SalesReturnStatus;
import com.gnurt.erp.modules.sales.infrastructure.DeliveryOrderRepository;
import com.gnurt.erp.modules.sales.infrastructure.SalesReturnRepository;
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
 * Sales Returns: receiving returned goods restores stock at the original delivery cost and
 * posts the COGS reversal (docs/design/issue-29-delivery-invoice-return-api.md §4).
 */
@Service
public class SalesReturnService {

    private static final String ACCOUNT_INVENTORY = "1200";
    private static final String ACCOUNT_COGS = "5010";

    private final SalesReturnRepository returnRepository;
    private final DeliveryOrderRepository deliveryOrderRepository;
    private final InventoryFacade inventoryFacade;
    private final AccountingFacade accountingFacade;
    private final MasterDataFacade masterDataFacade;
    private final DocumentSequenceService documentSequenceService;
    private final ApplicationEventPublisher events;

    public SalesReturnService(SalesReturnRepository returnRepository,
                              DeliveryOrderRepository deliveryOrderRepository,
                              InventoryFacade inventoryFacade,
                              AccountingFacade accountingFacade,
                              MasterDataFacade masterDataFacade,
                              DocumentSequenceService documentSequenceService,
                              ApplicationEventPublisher events) {
        this.returnRepository = returnRepository;
        this.deliveryOrderRepository = deliveryOrderRepository;
        this.inventoryFacade = inventoryFacade;
        this.accountingFacade = accountingFacade;
        this.masterDataFacade = masterDataFacade;
        this.documentSequenceService = documentSequenceService;
        this.events = events;
    }

    @Transactional(readOnly = true)
    public PageResponse<SalesReturnResponse> list(String search, SalesReturnStatus status, Pageable pageable) {
        Specification<SalesReturn> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (search != null && !search.isBlank()) {
                predicates.add(cb.like(cb.lower(root.get("returnNo")),
                        "%" + search.trim().toLowerCase(Locale.ROOT) + "%"));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        Page<SalesReturn> page = returnRepository.findAll(spec, pageable);
        return PageResponse.of(page, this::toResponse);
    }

    @Transactional(readOnly = true)
    public SalesReturnResponse get(UUID id) {
        return toResponse(findReturn(id));
    }

    @Transactional
    public SalesReturnResponse create(SaveReturnRequest request) {
        if (request.reason() == null || request.reason().isBlank()) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "A reason is required for a sales return",
                    List.of(new AppException.FieldIssue("reason", "Reason must not be blank")));
        }
        DeliveryOrder deliveryOrder = deliveryOrderRepository.findWithLinesById(request.doId())
                .orElseThrow(() -> new AppException(ErrorCode.RESOURCE_NOT_FOUND,
                        "Delivery order not found: " + request.doId()));
        if (deliveryOrder.getStatus() != DeliveryOrderStatus.CONFIRMED) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Sales returns can only be created against a CONFIRMED delivery order (status "
                            + deliveryOrder.getStatus() + ")");
        }
        List<SalesReturnLine> lines = buildLines(deliveryOrder, request.lines());

        SalesReturn salesReturn = new SalesReturn(
                documentSequenceService.nextNumber(DocumentType.SALES_RETURN),
                deliveryOrder.getId(), deliveryOrder.getCustomerId(), deliveryOrder.getWarehouseId(),
                request.returnDate(), request.reason().trim());
        salesReturn.replaceLines(lines);
        SalesReturn saved = returnRepository.save(salesReturn);
        events.publishEvent(AuditLogEvent.of("SALES_RETURN_CREATE", "SALES_RETURN", saved.getId(),
                saved.getReturnNo(), null, snapshot(saved)));
        return toResponse(saved);
    }

    @Transactional
    public SalesReturnResponse update(UUID id, SaveReturnRequest request) {
        SalesReturn salesReturn = findReturn(id);
        if (!salesReturn.getStatus().canEdit()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Sales return can only be edited in DRAFT (status " + salesReturn.getStatus() + ")");
        }
        DeliveryOrder deliveryOrder = deliveryOrderRepository.findWithLinesById(salesReturn.getDoId())
                .orElseThrow(() -> new AppException(ErrorCode.RESOURCE_NOT_FOUND,
                        "Delivery order not found: " + salesReturn.getDoId()));
        List<SalesReturnLine> lines = buildLines(deliveryOrder, request.lines());
        salesReturn.update(request.returnDate(), request.reason());
        salesReturn.replaceLines(List.of());
        returnRepository.saveAndFlush(salesReturn);
        salesReturn.replaceLines(lines);
        returnRepository.saveAndFlush(salesReturn);
        return toResponse(salesReturn);
    }

    @Transactional
    public SalesReturnResponse submit(UUID id) {
        SalesReturn salesReturn = findReturn(id);
        salesReturn.submit();
        returnRepository.saveAndFlush(salesReturn);
        events.publishEvent(AuditLogEvent.of("SALES_RETURN_SUBMIT", "SALES_RETURN", salesReturn.getId(),
                salesReturn.getReturnNo(), null, snapshot(salesReturn)));
        return toResponse(salesReturn);
    }

    @Transactional
    public SalesReturnResponse approve(UUID id, UUID actorId) {
        SalesReturn salesReturn = findReturn(id);
        salesReturn.approve(actorId);
        returnRepository.saveAndFlush(salesReturn);
        events.publishEvent(AuditLogEvent.of("SALES_RETURN_APPROVE", "SALES_RETURN", salesReturn.getId(),
                salesReturn.getReturnNo(), null, snapshot(salesReturn)));
        return toResponse(salesReturn);
    }

    /**
     * Receives the returned goods: restores stock at the original DO unit cost and posts
     * DR 1200 Inventory / CR 5010 COGS (COGS reversal).
     */
    @Transactional
    public SalesReturnResponse receive(UUID id) {
        SalesReturn salesReturn = findReturn(id);
        if (!salesReturn.getStatus().canReceive()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Sales return must be APPROVED before receiving (status " + salesReturn.getStatus() + ")");
        }

        var movementDate = salesReturn.getReturnDate().atStartOfDay(ZoneOffset.UTC).toInstant();
        BigDecimal totalCost = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);

        List<SalesReturnLine> sortedLines = salesReturn.getLines().stream()
                .sorted(Comparator.comparing(SalesReturnLine::getProductId))
                .toList();
        for (SalesReturnLine line : sortedLines) {
            inventoryFacade.receive(new InventoryMovementCommand(
                    salesReturn.getWarehouseId(), line.getProductId(), line.getReturnedQty(),
                    line.getUnitCost(), MovementType.RETURN_IN, "SALES_RETURN",
                    salesReturn.getId(), salesReturn.getReturnNo(), movementDate, salesReturn.getReason()));
            totalCost = totalCost.add(line.totalCost());
        }

        if (totalCost.signum() > 0) {
            accountingFacade.postEntry(new JournalEntryCommand(
                    salesReturn.getReturnDate(), "Sales return " + salesReturn.getReturnNo(),
                    JournalSourceType.SALES_RETURN, salesReturn.getId(), salesReturn.getReturnNo(),
                    List.of(new JournalLineCommand(ACCOUNT_INVENTORY, null, null, totalCost, BigDecimal.ZERO,
                                    "Inventory restored"),
                            new JournalLineCommand(ACCOUNT_COGS, null, null, BigDecimal.ZERO, totalCost,
                                    "COGS reversal"))));
        }

        salesReturn.receive();
        returnRepository.saveAndFlush(salesReturn);
        events.publishEvent(AuditLogEvent.of("SALES_RETURN_RECEIVE", "SALES_RETURN", salesReturn.getId(),
                salesReturn.getReturnNo(), null, snapshot(salesReturn)));
        return toResponse(salesReturn);
    }

    @Transactional
    public SalesReturnResponse cancel(UUID id) {
        SalesReturn salesReturn = findReturn(id);
        salesReturn.cancel();
        returnRepository.saveAndFlush(salesReturn);
        events.publishEvent(AuditLogEvent.of("SALES_RETURN_CANCEL", "SALES_RETURN", salesReturn.getId(),
                salesReturn.getReturnNo(), null, snapshot(salesReturn)));
        return toResponse(salesReturn);
    }

    // ---------------------------------------------------------------- helpers

    private SalesReturn findReturn(UUID id) {
        return returnRepository.findWithLinesById(id)
                .orElseThrow(() -> new AppException(ErrorCode.RESOURCE_NOT_FOUND,
                        "Sales return not found: " + id));
    }

    private List<SalesReturnLine> buildLines(DeliveryOrder deliveryOrder, List<ReturnLineRequest> requests) {
        Map<UUID, DeliveryOrderLine> doLines = new HashMap<>();
        deliveryOrder.getLines().forEach(line -> doLines.put(line.getId(), line));

        Set<UUID> seen = new HashSet<>();
        List<SalesReturnLine> lines = new ArrayList<>();
        for (ReturnLineRequest request : requests) {
            if (!seen.add(request.doLineId())) {
                throw new AppException(ErrorCode.VALIDATION_ERROR, "Duplicate DO line in sales return",
                        List.of(new AppException.FieldIssue("lines", "Each DO line may appear only once")));
            }
            DeliveryOrderLine doLine = doLines.get(request.doLineId());
            if (doLine == null) {
                throw new AppException(ErrorCode.VALIDATION_ERROR,
                        "DO line does not belong to delivery order " + deliveryOrder.getDoNo(),
                        List.of(new AppException.FieldIssue("doLineId", "Unknown DO line")));
            }
            if (request.returnedQty().compareTo(doLine.getDeliveredQty()) > 0) {
                throw new AppException(ErrorCode.VALIDATION_ERROR,
                        "Returned quantity " + request.returnedQty().toPlainString()
                                + " exceeds the delivered quantity " + doLine.getDeliveredQty().toPlainString(),
                        List.of(new AppException.FieldIssue("lines.returnedQty",
                                "Exceeds delivered quantity (" + doLine.getDeliveredQty().toPlainString() + ")")));
            }
            lines.add(new SalesReturnLine(doLine.getId(), doLine.getProductId(), request.returnedQty(),
                    doLine.getUnitCost()));
        }
        return lines;
    }

    private SalesReturnResponse toResponse(SalesReturn salesReturn) {
        DeliveryOrder deliveryOrder = deliveryOrderRepository.findById(salesReturn.getDoId()).orElse(null);
        CustomerInfo customer = masterDataFacade.findCustomer(salesReturn.getCustomerId()).orElse(null);
        WarehouseInfo warehouse = masterDataFacade.findWarehouse(salesReturn.getWarehouseId()).orElse(null);
        Set<UUID> productIds = new HashSet<>();
        salesReturn.getLines().forEach(line -> productIds.add(line.getProductId()));
        Map<UUID, ProductInfo> products = masterDataFacade.findProducts(productIds);

        List<ReturnLineResponse> lines = salesReturn.getLines().stream()
                .map(line -> {
                    ProductInfo product = products.get(line.getProductId());
                    return new ReturnLineResponse(line.getId(), line.getDoLineId(), line.getProductId(),
                            product != null ? product.sku() : null,
                            product != null ? product.name() : null,
                            line.getReturnedQty(), line.getUnitCost());
                })
                .toList();

        return new SalesReturnResponse(salesReturn.getId(), salesReturn.getReturnNo(),
                salesReturn.getDoId(), deliveryOrder != null ? deliveryOrder.getDoNo() : null,
                salesReturn.getCustomerId(), customer != null ? customer.name() : null,
                salesReturn.getWarehouseId(), warehouse != null ? warehouse.code() : null,
                salesReturn.getReturnDate(), salesReturn.getReason(), salesReturn.getStatus().name(),
                salesReturn.getApprovedBy(), salesReturn.getApprovedAt(), salesReturn.getVersion(), lines);
    }

    private Map<String, Object> snapshot(SalesReturn salesReturn) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("returnNo", salesReturn.getReturnNo());
        snapshot.put("doId", salesReturn.getDoId());
        snapshot.put("status", salesReturn.getStatus().name());
        snapshot.put("totalCost", salesReturn.totalCost().toPlainString());
        return snapshot;
    }
}
