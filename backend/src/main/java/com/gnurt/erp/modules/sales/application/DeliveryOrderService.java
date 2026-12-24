package com.gnurt.erp.modules.sales.application;

import com.gnurt.erp.modules.accounting.api.AccountingFacade;
import com.gnurt.erp.modules.accounting.api.dto.AccountingFacadeDtos.JournalEntryCommand;
import com.gnurt.erp.modules.accounting.api.dto.AccountingFacadeDtos.JournalLineCommand;
import com.gnurt.erp.modules.accounting.domain.JournalSourceType;
import com.gnurt.erp.modules.inventory.api.InventoryFacade;
import com.gnurt.erp.modules.inventory.api.dto.InventoryFacadeDtos.InventoryMovementCommand;
import com.gnurt.erp.modules.inventory.api.dto.InventoryFacadeDtos.StockMovementResult;
import com.gnurt.erp.modules.inventory.domain.MovementType;
import com.gnurt.erp.modules.masterdata.api.MasterDataDtosFacade.CustomerInfo;
import com.gnurt.erp.modules.masterdata.api.MasterDataDtosFacade.ProductInfo;
import com.gnurt.erp.modules.masterdata.api.MasterDataDtosFacade.WarehouseInfo;
import com.gnurt.erp.modules.masterdata.api.MasterDataFacade;
import com.gnurt.erp.modules.sales.api.dto.SalesDocsDtos.DeliveryOrderResponse;
import com.gnurt.erp.modules.sales.api.dto.SalesDocsDtos.DoLineRequest;
import com.gnurt.erp.modules.sales.api.dto.SalesDocsDtos.DoLineResponse;
import com.gnurt.erp.modules.sales.api.dto.SalesDocsDtos.SaveDoRequest;
import com.gnurt.erp.modules.sales.domain.DeliveryOrder;
import com.gnurt.erp.modules.sales.domain.DeliveryOrderLine;
import com.gnurt.erp.modules.sales.domain.DeliveryOrderStatus;
import com.gnurt.erp.modules.sales.domain.SalesOrder;
import com.gnurt.erp.modules.sales.domain.SalesOrderLine;
import com.gnurt.erp.modules.sales.domain.SalesOrderStatus;
import com.gnurt.erp.modules.sales.infrastructure.DeliveryOrderRepository;
import com.gnurt.erp.modules.sales.infrastructure.SalesOrderRepository;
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
 * Delivery Order confirmation: issues reserved stock at the current MAC and posts the COGS
 * journal entry (docs/design/issue-29-delivery-invoice-return-api.md §2).
 */
@Service
public class DeliveryOrderService {

    private static final String ACCOUNT_COGS = "5010";
    private static final String ACCOUNT_INVENTORY = "1200";

    private final DeliveryOrderRepository doRepository;
    private final SalesOrderRepository salesOrderRepository;
    private final InventoryFacade inventoryFacade;
    private final AccountingFacade accountingFacade;
    private final MasterDataFacade masterDataFacade;
    private final DocumentSequenceService documentSequenceService;
    private final ApplicationEventPublisher events;

    public DeliveryOrderService(DeliveryOrderRepository doRepository,
                                SalesOrderRepository salesOrderRepository,
                                InventoryFacade inventoryFacade,
                                AccountingFacade accountingFacade,
                                MasterDataFacade masterDataFacade,
                                DocumentSequenceService documentSequenceService,
                                ApplicationEventPublisher events) {
        this.doRepository = doRepository;
        this.salesOrderRepository = salesOrderRepository;
        this.inventoryFacade = inventoryFacade;
        this.accountingFacade = accountingFacade;
        this.masterDataFacade = masterDataFacade;
        this.documentSequenceService = documentSequenceService;
        this.events = events;
    }

    @Transactional(readOnly = true)
    public PageResponse<DeliveryOrderResponse> list(String search, DeliveryOrderStatus status, Pageable pageable) {
        Specification<DeliveryOrder> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (search != null && !search.isBlank()) {
                predicates.add(cb.like(cb.lower(root.get("doNo")),
                        "%" + search.trim().toLowerCase(Locale.ROOT) + "%"));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        Page<DeliveryOrder> page = doRepository.findAll(spec, pageable);
        return PageResponse.of(page, this::toResponse);
    }

    @Transactional(readOnly = true)
    public DeliveryOrderResponse get(UUID id) {
        return toResponse(findDo(id));
    }

    @Transactional
    public DeliveryOrderResponse create(SaveDoRequest request) {
        SalesOrder order = salesOrderRepository.findWithLinesById(request.soId())
                .orElseThrow(() -> new AppException(ErrorCode.RESOURCE_NOT_FOUND,
                        "Sales order not found: " + request.soId()));
        if (order.getStatus() != SalesOrderStatus.APPROVED
                && order.getStatus() != SalesOrderStatus.PARTIALLY_DELIVERED) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Delivery orders can only be created for APPROVED or PARTIALLY_DELIVERED sales orders (status "
                            + order.getStatus() + ")");
        }
        List<DeliveryOrderLine> lines = buildLines(order, request.lines());

        DeliveryOrder deliveryOrder = new DeliveryOrder(
                documentSequenceService.nextNumber(DocumentType.DELIVERY_ORDER),
                order.getId(), order.getCustomerId(), order.getWarehouseId(),
                request.deliveryDate(), request.shippingAddress(), request.notes());
        deliveryOrder.replaceLines(lines);
        DeliveryOrder saved = doRepository.save(deliveryOrder);
        events.publishEvent(AuditLogEvent.of("DELIVERY_ORDER_CREATE", "DELIVERY_ORDER", saved.getId(),
                saved.getDoNo(), null, snapshot(saved)));
        return toResponse(saved);
    }

    @Transactional
    public DeliveryOrderResponse update(UUID id, SaveDoRequest request) {
        DeliveryOrder deliveryOrder = findDo(id);
        if (!deliveryOrder.getStatus().canEdit()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Delivery order can only be edited in DRAFT (status " + deliveryOrder.getStatus() + ")");
        }
        SalesOrder order = salesOrderRepository.findWithLinesById(deliveryOrder.getSoId())
                .orElseThrow(() -> new AppException(ErrorCode.RESOURCE_NOT_FOUND,
                        "Sales order not found: " + deliveryOrder.getSoId()));
        List<DeliveryOrderLine> lines = buildLines(order, request.lines());
        deliveryOrder.update(request.deliveryDate(), request.shippingAddress(), request.notes());
        deliveryOrder.replaceLines(List.of());
        doRepository.saveAndFlush(deliveryOrder);
        deliveryOrder.replaceLines(lines);
        doRepository.saveAndFlush(deliveryOrder);
        return toResponse(deliveryOrder);
    }

    /**
     * Confirms the delivery: issues the reserved stock at the current MAC, updates the sales
     * order delivered quantities/status and posts DR 5010 COGS / CR 1200 Inventory.
     */
    @Transactional
    public DeliveryOrderResponse confirm(UUID id, UUID actorId) {
        DeliveryOrder deliveryOrder = findDo(id);
        if (!deliveryOrder.getStatus().canConfirm()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Cannot confirm a delivery order in status " + deliveryOrder.getStatus());
        }
        SalesOrder order = salesOrderRepository.findWithLinesById(deliveryOrder.getSoId())
                .orElseThrow(() -> new AppException(ErrorCode.RESOURCE_NOT_FOUND,
                        "Sales order not found: " + deliveryOrder.getSoId()));
        if (order.getStatus() != SalesOrderStatus.APPROVED
                && order.getStatus() != SalesOrderStatus.PARTIALLY_DELIVERED) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Cannot deliver a sales order in status " + order.getStatus());
        }

        Map<UUID, SalesOrderLine> soLines = new HashMap<>();
        order.getLines().forEach(line -> soLines.put(line.getId(), line));

        List<DeliveryOrderLine> sortedLines = deliveryOrder.getLines().stream()
                .sorted(Comparator.comparing(DeliveryOrderLine::getProductId))
                .toList();
        var movementDate = deliveryOrder.getDeliveryDate().atStartOfDay(ZoneOffset.UTC).toInstant();
        BigDecimal totalCost = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);

        for (DeliveryOrderLine line : sortedLines) {
            SalesOrderLine soLine = soLines.get(line.getSoLineId());
            if (soLine == null) {
                throw new AppException(ErrorCode.VALIDATION_ERROR,
                        "SO line does not belong to sales order " + order.getSoNo());
            }
            BigDecimal remaining = soLine.remainingToDeliver();
            if (line.getDeliveredQty().compareTo(remaining) > 0) {
                throw new AppException(ErrorCode.VALIDATION_ERROR,
                        "Delivered quantity " + line.getDeliveredQty().toPlainString()
                                + " exceeds the remaining quantity " + remaining.toPlainString()
                                + " of " + order.getSoNo(),
                        List.of(new AppException.FieldIssue("lines.deliveredQty",
                                "Exceeds remaining quantity (" + remaining.toPlainString() + ")")));
            }

            StockMovementResult result = inventoryFacade.issueReserved(new InventoryMovementCommand(
                    deliveryOrder.getWarehouseId(), line.getProductId(), line.getDeliveredQty(), null,
                    MovementType.OUT, "DO", deliveryOrder.getId(), deliveryOrder.getDoNo(),
                    movementDate, deliveryOrder.getNotes()));
            line.stampUnitCost(result.unitCost());
            totalCost = totalCost.add(line.getDeliveredQty().multiply(result.unitCost()));
            soLine.registerDelivery(line.getDeliveredQty());
        }

        order.refreshDeliveryStatus();
        salesOrderRepository.saveAndFlush(order);

        if (totalCost.signum() > 0) {
            accountingFacade.postEntry(new JournalEntryCommand(
                    deliveryOrder.getDeliveryDate(),
                    "Delivery " + deliveryOrder.getDoNo() + " for " + order.getSoNo(),
                    JournalSourceType.DO, deliveryOrder.getId(), deliveryOrder.getDoNo(),
                    List.of(new JournalLineCommand(ACCOUNT_COGS, null, null, totalCost, BigDecimal.ZERO,
                                    "Cost of goods delivered"),
                            new JournalLineCommand(ACCOUNT_INVENTORY, null, null, BigDecimal.ZERO, totalCost,
                                    "Inventory issued"))));
        }

        deliveryOrder.confirm(actorId);
        doRepository.saveAndFlush(deliveryOrder);
        events.publishEvent(AuditLogEvent.of("DELIVERY_ORDER_CONFIRM", "DELIVERY_ORDER", deliveryOrder.getId(),
                deliveryOrder.getDoNo(), null, snapshot(deliveryOrder)));
        return toResponse(deliveryOrder);
    }

    @Transactional
    public DeliveryOrderResponse cancel(UUID id) {
        DeliveryOrder deliveryOrder = findDo(id);
        deliveryOrder.cancel();
        doRepository.saveAndFlush(deliveryOrder);
        events.publishEvent(AuditLogEvent.of("DELIVERY_ORDER_CANCEL", "DELIVERY_ORDER", deliveryOrder.getId(),
                deliveryOrder.getDoNo(), null, snapshot(deliveryOrder)));
        return toResponse(deliveryOrder);
    }

    // ---------------------------------------------------------------- helpers

    DeliveryOrder findDo(UUID id) {
        return doRepository.findWithLinesById(id)
                .orElseThrow(() -> new AppException(ErrorCode.RESOURCE_NOT_FOUND,
                        "Delivery order not found: " + id));
    }

    private List<DeliveryOrderLine> buildLines(SalesOrder order, List<DoLineRequest> requests) {
        Map<UUID, SalesOrderLine> soLines = new HashMap<>();
        order.getLines().forEach(line -> soLines.put(line.getId(), line));

        Set<UUID> seen = new HashSet<>();
        List<DeliveryOrderLine> lines = new ArrayList<>();
        for (DoLineRequest request : requests) {
            if (!seen.add(request.soLineId())) {
                throw new AppException(ErrorCode.VALIDATION_ERROR, "Duplicate SO line in delivery order",
                        List.of(new AppException.FieldIssue("lines", "Each SO line may appear only once")));
            }
            SalesOrderLine soLine = soLines.get(request.soLineId());
            if (soLine == null) {
                throw new AppException(ErrorCode.VALIDATION_ERROR,
                        "SO line does not belong to sales order " + order.getSoNo(),
                        List.of(new AppException.FieldIssue("soLineId", "Unknown SO line")));
            }
            BigDecimal remaining = soLine.remainingToDeliver();
            if (request.deliveredQty().compareTo(remaining) > 0) {
                throw new AppException(ErrorCode.VALIDATION_ERROR,
                        "Delivered quantity " + request.deliveredQty().toPlainString()
                                + " exceeds the remaining quantity " + remaining.toPlainString()
                                + " of " + order.getSoNo(),
                        List.of(new AppException.FieldIssue("lines.deliveredQty",
                                "Exceeds remaining quantity (" + remaining.toPlainString() + ")")));
            }
            lines.add(new DeliveryOrderLine(soLine.getId(), soLine.getProductId(), request.deliveredQty()));
        }
        return lines;
    }

    DeliveryOrderResponse toResponse(DeliveryOrder deliveryOrder) {
        SalesOrder order = salesOrderRepository.findById(deliveryOrder.getSoId()).orElse(null);
        CustomerInfo customer = masterDataFacade.findCustomer(deliveryOrder.getCustomerId()).orElse(null);
        WarehouseInfo warehouse = masterDataFacade.findWarehouse(deliveryOrder.getWarehouseId()).orElse(null);
        Set<UUID> productIds = new HashSet<>();
        deliveryOrder.getLines().forEach(line -> productIds.add(line.getProductId()));
        Map<UUID, ProductInfo> products = masterDataFacade.findProducts(productIds);
        boolean showCost = CostVisibility.canReadCost();

        List<DoLineResponse> lines = deliveryOrder.getLines().stream()
                .map(line -> {
                    ProductInfo product = products.get(line.getProductId());
                    BigDecimal unitCost = showCost && line.getUnitCost().signum() > 0 ? line.getUnitCost() : null;
                    return new DoLineResponse(line.getId(), line.getSoLineId(), line.getProductId(),
                            product != null ? product.sku() : null,
                            product != null ? product.name() : null,
                            line.getDeliveredQty(), unitCost);
                })
                .toList();

        return new DeliveryOrderResponse(deliveryOrder.getId(), deliveryOrder.getDoNo(),
                deliveryOrder.getSoId(), order != null ? order.getSoNo() : null,
                deliveryOrder.getCustomerId(), customer != null ? customer.name() : null,
                deliveryOrder.getWarehouseId(), warehouse != null ? warehouse.code() : null,
                deliveryOrder.getDeliveryDate(), deliveryOrder.getStatus().name(),
                deliveryOrder.getShippingAddress(), deliveryOrder.getNotes(),
                deliveryOrder.getConfirmedBy(), deliveryOrder.getConfirmedAt(),
                deliveryOrder.getVersion(), lines);
    }

    private Map<String, Object> snapshot(DeliveryOrder deliveryOrder) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("doNo", deliveryOrder.getDoNo());
        snapshot.put("soId", deliveryOrder.getSoId());
        snapshot.put("status", deliveryOrder.getStatus().name());
        snapshot.put("deliveryDate", deliveryOrder.getDeliveryDate() == null ? null
                : deliveryOrder.getDeliveryDate().toString());
        return snapshot;
    }
}
