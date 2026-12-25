package com.gnurt.erp.modules.sales.application;

import com.gnurt.erp.modules.inventory.api.InventoryFacade;
import com.gnurt.erp.modules.masterdata.api.MasterDataDtosFacade.CustomerInfo;
import com.gnurt.erp.modules.masterdata.api.MasterDataDtosFacade.ProductInfo;
import com.gnurt.erp.modules.masterdata.api.MasterDataDtosFacade.WarehouseInfo;
import com.gnurt.erp.modules.masterdata.api.MasterDataFacade;
import com.gnurt.erp.modules.sales.api.dto.SalesDtos.SalesOrderLineRequest;
import com.gnurt.erp.modules.sales.api.dto.SalesDtos.SalesOrderLineResponse;
import com.gnurt.erp.modules.sales.api.dto.SalesDtos.SalesOrderResponse;
import com.gnurt.erp.modules.sales.api.dto.SalesDtos.SaveSalesOrderRequest;
import com.gnurt.erp.modules.sales.domain.SalesOrder;
import com.gnurt.erp.modules.sales.domain.SalesOrderLine;
import com.gnurt.erp.modules.sales.domain.SalesOrderStatus;
import com.gnurt.erp.modules.sales.infrastructure.SalesOrderRepository;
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
 * Sales Order approval with credit limit check and stock reservation
 * (docs/design/issue-11-sales-qt-so-api.md).
 */
@Service
public class SalesOrderService {

    private final SalesOrderRepository orderRepository;
    private final InventoryFacade inventoryFacade;
    private final MasterDataFacade masterDataFacade;
    private final DocumentSequenceService documentSequenceService;
    private final ApplicationEventPublisher events;

    private final ApprovalEngineFacade approvalEngineFacade;

    public SalesOrderService(SalesOrderRepository orderRepository,
                             InventoryFacade inventoryFacade,
                             MasterDataFacade masterDataFacade,
                             DocumentSequenceService documentSequenceService,
                             ApplicationEventPublisher events,
                             ApprovalEngineFacade approvalEngineFacade) {
        this.orderRepository = orderRepository;
        this.inventoryFacade = inventoryFacade;
        this.masterDataFacade = masterDataFacade;
        this.documentSequenceService = documentSequenceService;
        this.events = events;
        this.approvalEngineFacade = approvalEngineFacade;
    }

    @Transactional(readOnly = true)
    public PageResponse<SalesOrderResponse> list(String search, SalesOrderStatus status, Pageable pageable) {
        Specification<SalesOrder> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (search != null && !search.isBlank()) {
                predicates.add(cb.like(cb.lower(root.get("soNo")),
                        "%" + search.trim().toLowerCase(Locale.ROOT) + "%"));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        Page<SalesOrder> page = orderRepository.findAll(spec, pageable);
        return PageResponse.of(page, this::toResponse);
    }

    @Transactional(readOnly = true)
    public SalesOrderResponse get(UUID id) {
        return toResponse(findOrder(id));
    }

    @Transactional
    public SalesOrderResponse create(SaveSalesOrderRequest request, UUID actorId) {
        return create(request, actorId, null);
    }

    @Transactional
    public SalesOrderResponse create(SaveSalesOrderRequest request, UUID actorId, UUID quotationId) {
        validateRequest(request);
        SalesOrder order = new SalesOrder(
                documentSequenceService.nextNumber(DocumentType.SALES_ORDER),
                quotationId, request.customerId(), request.warehouseId(), actorId,
                request.orderDate(), request.expectedDeliveryDate(), request.notes());
        order.replaceLines(buildLines(request.lines()));
        SalesOrder saved = orderRepository.save(order);
        events.publishEvent(AuditLogEvent.of("SALES_ORDER_CREATE", "SALES_ORDER", saved.getId(),
                saved.getSoNo(), null, snapshot(saved)));
        return toResponse(saved);
    }

    @Transactional
    public SalesOrderResponse update(UUID id, SaveSalesOrderRequest request) {
        SalesOrder order = findOrder(id);
        if (!order.getStatus().canEdit()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Sales order can only be edited in DRAFT or REJECTED (status " + order.getStatus() + ")");
        }
        if (request.version() != null && request.version() != order.getVersion()) {
            throw new AppException(ErrorCode.OPTIMISTIC_LOCK_CONFLICT,
                    "Sales order was modified by another user (expected version " + request.version()
                            + ", current " + order.getVersion() + ")");
        }
        validateRequest(request);
        Map<String, Object> before = snapshot(order);
        order.update(request.customerId(), request.warehouseId(), request.expectedDeliveryDate(), request.notes());
        // Sync lines in place so the unique (so_id, product_id) key never collides.
        Map<UUID, SalesOrderLine> existing = new HashMap<>();
        order.getLines().forEach(line -> existing.put(line.getProductId(), line));
        Set<UUID> requested = new HashSet<>();
        for (SalesOrderLineRequest req : request.lines()) {
            requested.add(req.productId());
            SalesOrderLine line = existing.get(req.productId());
            if (line != null) {
                line.updateValues(req.orderedQty(), req.unitPrice(), req.discountRate(), req.taxRate());
            } else {
                order.addLine(new SalesOrderLine(req.productId(), req.orderedQty(), req.unitPrice(),
                        req.discountRate(), req.taxRate()));
            }
        }
        existing.keySet().stream().filter(productId -> !requested.contains(productId)).forEach(order::removeLine);
        order.recalculateTotals();
        orderRepository.saveAndFlush(order);
        events.publishEvent(AuditLogEvent.of("SALES_ORDER_UPDATE", "SALES_ORDER", order.getId(),
                order.getSoNo(), before, snapshot(order)));
        return toResponse(order);
    }

    @Transactional
    public SalesOrderResponse submit(UUID id) {
        SalesOrder order = findOrder(id);
        order.submit();
        orderRepository.saveAndFlush(order);
        approvalEngineFacade.initiate("SO", order.getId(), order.getSoNo(), order.getTotalAmount());
        events.publishEvent(AuditLogEvent.of("SALES_ORDER_SUBMIT", "SALES_ORDER", order.getId(),
                order.getSoNo(), null, snapshot(order)));
        return toResponse(order);
    }

    /**
     * Approves the order inside one transaction: credit-limit check, then stock reservation for
     * every line (sorted by productId) through {@code InventoryFacade.reserve}.
     */
    @Transactional
    public SalesOrderResponse approve(UUID id, UUID actorId) {
        SalesOrder order = findOrder(id);
        if (!order.getStatus().canApprove()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Cannot approve a sales order in status " + order.getStatus());
        }

        CustomerInfo customer = masterDataFacade.findCustomer(order.getCustomerId())
                .orElseThrow(() -> new AppException(ErrorCode.RESOURCE_NOT_FOUND,
                        "Customer not found: " + order.getCustomerId()));
        // Current AR balance is 0 until invoices exist (Phase 3); credit limit must cover the order total.
        BigDecimal currentArBalance = BigDecimal.ZERO;
        BigDecimal projected = currentArBalance.add(order.getTotalAmount());
        if (projected.compareTo(customer.creditLimit()) > 0) {
            throw new AppException(ErrorCode.CREDIT_LIMIT_EXCEEDED,
                    "Customer " + customer.code() + " credit limit " + customer.creditLimit().toPlainString()
                            + " would be exceeded by order total " + order.getTotalAmount().toPlainString());
        }

        List<SalesOrderLine> sortedLines = order.getLines().stream()
                .sorted(Comparator.comparing(SalesOrderLine::getProductId))
                .toList();
        for (SalesOrderLine line : sortedLines) {
            inventoryFacade.reserve(order.getWarehouseId(), line.getProductId(), line.getOrderedQty());
        }
        order.markReserved();
        order.approve(actorId);
        orderRepository.saveAndFlush(order);

        events.publishEvent(AuditLogEvent.of("SALES_ORDER_APPROVE", "SALES_ORDER", order.getId(),
                order.getSoNo(), null, snapshot(order)));
        return toResponse(order);
    }

    @Transactional
    public SalesOrderResponse reject(UUID id, UUID actorId, String reason) {
        SalesOrder order = findOrder(id);
        order.reject(actorId, reason);
        orderRepository.saveAndFlush(order);
        Map<String, Object> after = snapshot(order);
        after.put("reason", reason);
        events.publishEvent(AuditLogEvent.of("SALES_ORDER_REJECT", "SALES_ORDER", order.getId(),
                order.getSoNo(), null, after));
        return toResponse(order);
    }

    /** Cancelling an APPROVED order releases its reserved stock back to available. */
    @Transactional
    public SalesOrderResponse cancel(UUID id, String reason) {
        if (reason == null || reason.isBlank()) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "A cancellation reason is required",
                    List.of(new AppException.FieldIssue("reason", "Reason must not be blank")));
        }
        SalesOrder order = findOrder(id);
        if (order.getStatus() == SalesOrderStatus.APPROVED) {
            order.getLines().stream()
                    .filter(line -> line.getReservedQty().signum() > 0)
                    .sorted(Comparator.comparing(SalesOrderLine::getProductId))
                    .forEach(line -> inventoryFacade.releaseReservation(
                            order.getWarehouseId(), line.getProductId(), line.getReservedQty()));
            order.releaseReserved();
        }
        order.cancel();
        orderRepository.saveAndFlush(order);
        Map<String, Object> after = snapshot(order);
        after.put("reason", reason);
        events.publishEvent(AuditLogEvent.of("SALES_ORDER_CANCEL", "SALES_ORDER", order.getId(),
                order.getSoNo(), null, after));
        return toResponse(order);
    }

    // ---------------------------------------------------------------- helpers

    SalesOrder findOrder(UUID id) {
        return orderRepository.findWithLinesById(id)
                .orElseThrow(() -> new AppException(ErrorCode.RESOURCE_NOT_FOUND, "Sales order not found: " + id));
    }

    void validateRequest(SaveSalesOrderRequest request) {
        if (masterDataFacade.findCustomer(request.customerId()).isEmpty()) {
            throw new AppException(ErrorCode.RESOURCE_NOT_FOUND, "Customer not found: " + request.customerId());
        }
        if (masterDataFacade.findWarehouse(request.warehouseId()).isEmpty()) {
            throw new AppException(ErrorCode.RESOURCE_NOT_FOUND, "Warehouse not found: " + request.warehouseId());
        }
        Set<UUID> seen = new HashSet<>();
        for (SalesOrderLineRequest line : request.lines()) {
            if (!seen.add(line.productId())) {
                throw new AppException(ErrorCode.VALIDATION_ERROR, "Duplicate product in sales order lines",
                        List.of(new AppException.FieldIssue("lines", "Each product may appear only once")));
            }
            if (masterDataFacade.findProduct(line.productId()).isEmpty()) {
                throw new AppException(ErrorCode.RESOURCE_NOT_FOUND, "Product not found: " + line.productId());
            }
        }
    }

    private List<SalesOrderLine> buildLines(List<SalesOrderLineRequest> requests) {
        List<SalesOrderLine> lines = new ArrayList<>();
        for (SalesOrderLineRequest request : requests) {
            lines.add(new SalesOrderLine(request.productId(), request.orderedQty(), request.unitPrice(),
                    request.discountRate(), request.taxRate()));
        }
        return lines;
    }

    SalesOrderResponse toResponse(SalesOrder order) {
        CustomerInfo customer = masterDataFacade.findCustomer(order.getCustomerId()).orElse(null);
        WarehouseInfo warehouse = masterDataFacade.findWarehouse(order.getWarehouseId()).orElse(null);
        Set<UUID> productIds = new HashSet<>();
        order.getLines().forEach(line -> productIds.add(line.getProductId()));
        Map<UUID, ProductInfo> products = masterDataFacade.findProducts(productIds);

        List<SalesOrderLineResponse> lines = order.getLines().stream()
                .map(line -> {
                    ProductInfo product = products.get(line.getProductId());
                    return new SalesOrderLineResponse(line.getId(), line.getProductId(),
                            product != null ? product.sku() : null,
                            product != null ? product.name() : null,
                            product != null ? product.uomCode() : null,
                            line.getOrderedQty(), line.getReservedQty(), line.getDeliveredQty(),
                            line.getUnitPrice(), line.getDiscountRate(), line.getTaxRate(), line.getLineTotal());
                })
                .toList();

        return new SalesOrderResponse(order.getId(), order.getSoNo(), order.getQtId(),
                order.getCustomerId(), customer != null ? customer.name() : null,
                order.getWarehouseId(), warehouse != null ? warehouse.code() : null,
                order.getSalespersonId(), order.getOrderDate(), order.getExpectedDeliveryDate(),
                order.getStatus().name(), order.getSubtotal(), order.getDiscountAmount(),
                order.getTaxAmount(), order.getTotalAmount(), order.getNotes(), order.getApprovedBy(),
                order.getApprovedAt(), order.getVersion(), lines);
    }

    private Map<String, Object> snapshot(SalesOrder order) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("soNo", order.getSoNo());
        snapshot.put("customerId", order.getCustomerId());
        snapshot.put("warehouseId", order.getWarehouseId());
        snapshot.put("status", order.getStatus().name());
        snapshot.put("totalAmount", order.getTotalAmount().toPlainString());
        return snapshot;
    }

    static BigDecimal scale4(BigDecimal value) {
        return value == null ? BigDecimal.ZERO
                : value.setScale(4, java.math.RoundingMode.HALF_UP);
    }
}
