package com.gnurt.erp.modules.purchasing.application;

import com.gnurt.erp.modules.masterdata.api.MasterDataDtosFacade.ProductInfo;
import com.gnurt.erp.modules.masterdata.api.MasterDataDtosFacade.SupplierInfo;
import com.gnurt.erp.modules.masterdata.api.MasterDataDtosFacade.WarehouseInfo;
import com.gnurt.erp.modules.masterdata.api.MasterDataFacade;
import com.gnurt.erp.modules.purchasing.api.dto.PurchasingDtos.PoLineRequest;
import com.gnurt.erp.modules.purchasing.api.dto.PurchasingDtos.PoLineResponse;
import com.gnurt.erp.modules.purchasing.api.dto.PurchasingDtos.PurchaseOrderResponse;
import com.gnurt.erp.modules.purchasing.api.dto.PurchasingDtos.SavePurchaseOrderRequest;
import com.gnurt.erp.modules.purchasing.domain.PoStatus;
import com.gnurt.erp.modules.purchasing.domain.PurchaseOrder;
import com.gnurt.erp.modules.purchasing.domain.PurchaseOrderLine;
import com.gnurt.erp.modules.purchasing.infrastructure.PurchaseOrderRepository;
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
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Purchase Order API service (docs/design/issue-8-purchasing-pr-po-api.md).
 */
@Service
public class PurchaseOrderService {

    private final PurchaseOrderRepository orderRepository;
    private final MasterDataFacade masterDataFacade;
    private final DocumentSequenceService documentSequenceService;
    private final ApplicationEventPublisher events;

    private final ApprovalEngineFacade approvalEngineFacade;

    public PurchaseOrderService(PurchaseOrderRepository orderRepository,
                                MasterDataFacade masterDataFacade,
                                DocumentSequenceService documentSequenceService,
                                ApplicationEventPublisher events,
                                ApprovalEngineFacade approvalEngineFacade) {
        this.orderRepository = orderRepository;
        this.masterDataFacade = masterDataFacade;
        this.documentSequenceService = documentSequenceService;
        this.events = events;
        this.approvalEngineFacade = approvalEngineFacade;
    }

    @Transactional(readOnly = true)
    public PageResponse<PurchaseOrderResponse> list(String search, PoStatus status, Pageable pageable) {
        Specification<PurchaseOrder> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (search != null && !search.isBlank()) {
                predicates.add(cb.like(cb.lower(root.get("poNo")),
                        "%" + search.trim().toLowerCase(Locale.ROOT) + "%"));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        Page<PurchaseOrder> page = orderRepository.findAll(spec, pageable);
        return PageResponse.of(page, this::toResponse);
    }

    @Transactional(readOnly = true)
    public PurchaseOrderResponse get(UUID id) {
        return toResponse(findOrder(id));
    }

    @Transactional
    public PurchaseOrderResponse create(SavePurchaseOrderRequest request) {
        validateRequest(request);
        PurchaseOrder order = new PurchaseOrder(
                documentSequenceService.nextNumber(DocumentType.PURCHASE_ORDER),
                request.prId(), request.supplierId(), request.warehouseId(),
                request.orderDate(), request.expectedDate(), request.notes());
        order.replaceLines(buildLines(request.lines()));
        PurchaseOrder saved = orderRepository.save(order);
        events.publishEvent(AuditLogEvent.of("PURCHASE_ORDER_CREATE", "PURCHASE_ORDER", saved.getId(),
                saved.getPoNo(), null, snapshot(saved)));
        return toResponse(saved);
    }

    @Transactional
    public PurchaseOrderResponse update(UUID id, SavePurchaseOrderRequest request) {
        PurchaseOrder order = findOrder(id);
        if (!order.getStatus().canEdit()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Purchase order can only be edited in DRAFT or REJECTED (status " + order.getStatus() + ")");
        }
        if (request.version() != null && request.version() != order.getVersion()) {
            throw new AppException(ErrorCode.OPTIMISTIC_LOCK_CONFLICT,
                    "Purchase order was modified by another user (expected version " + request.version()
                            + ", current " + order.getVersion() + ")");
        }
        validateRequest(request);
        Map<String, Object> before = snapshot(order);
        order.update(request.supplierId(), request.warehouseId(), request.expectedDate(), request.notes());

        // Sync lines in place (update existing rows, add new, drop removed) so the unique
        // (po_id, product_id) key never collides and the version bumps exactly once.
        Map<UUID, PurchaseOrderLine> existing = new java.util.HashMap<>();
        order.getLines().forEach(line -> existing.put(line.getProductId(), line));
        Set<UUID> requested = new HashSet<>();
        for (PoLineRequest req : request.lines()) {
            requested.add(req.productId());
            PurchaseOrderLine line = existing.get(req.productId());
            if (line != null) {
                line.updateValues(req.orderedQty(), req.unitPrice(), req.discountRate(), req.taxRate());
            } else {
                order.addLine(new PurchaseOrderLine(req.productId(), req.orderedQty(), req.unitPrice(),
                        req.discountRate(), req.taxRate()));
            }
        }
        existing.keySet().stream().filter(productId -> !requested.contains(productId)).forEach(order::removeLine);
        order.recalculateTotals();
        orderRepository.saveAndFlush(order);
        events.publishEvent(AuditLogEvent.of("PURCHASE_ORDER_UPDATE", "PURCHASE_ORDER", order.getId(),
                order.getPoNo(), before, snapshot(order)));
        return toResponse(order);
    }

    @Transactional
    public PurchaseOrderResponse submit(UUID id) {
        PurchaseOrder order = findOrder(id);
        order.submit();
        orderRepository.saveAndFlush(order);
        approvalEngineFacade.initiate("PO", order.getId(), order.getPoNo(), order.getTotalAmount());
        events.publishEvent(AuditLogEvent.of("PURCHASE_ORDER_SUBMIT", "PURCHASE_ORDER", order.getId(),
                order.getPoNo(), null, snapshot(order)));
        return toResponse(order);
    }

    @Transactional
    public PurchaseOrderResponse approve(UUID id, UUID actorId) {
        PurchaseOrder order = findOrder(id);
        order.approve(actorId);
        orderRepository.saveAndFlush(order);
        events.publishEvent(AuditLogEvent.of("PURCHASE_ORDER_APPROVE", "PURCHASE_ORDER", order.getId(),
                order.getPoNo(), null, snapshot(order)));
        return toResponse(order);
    }

    @Transactional
    public PurchaseOrderResponse reject(UUID id, UUID actorId, String reason) {
        PurchaseOrder order = findOrder(id);
        order.reject(actorId, reason);
        orderRepository.saveAndFlush(order);
        Map<String, Object> after = snapshot(order);
        after.put("reason", reason);
        events.publishEvent(AuditLogEvent.of("PURCHASE_ORDER_REJECT", "PURCHASE_ORDER", order.getId(),
                order.getPoNo(), null, after));
        return toResponse(order);
    }

    @Transactional
    public PurchaseOrderResponse cancel(UUID id, String reason) {
        if (reason == null || reason.isBlank()) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "A cancellation reason is required",
                    List.of(new AppException.FieldIssue("reason", "Reason must not be blank")));
        }
        PurchaseOrder order = findOrder(id);
        order.cancel();
        orderRepository.saveAndFlush(order);
        Map<String, Object> after = snapshot(order);
        after.put("reason", reason);
        events.publishEvent(AuditLogEvent.of("PURCHASE_ORDER_CANCEL", "PURCHASE_ORDER", order.getId(),
                order.getPoNo(), null, after));
        return toResponse(order);
    }

    // ---------------------------------------------------------------- helpers

    PurchaseOrder findOrder(UUID id) {
        return orderRepository.findWithLinesById(id)
                .orElseThrow(() -> new AppException(ErrorCode.RESOURCE_NOT_FOUND, "Purchase order not found: " + id));
    }

    private void validateRequest(SavePurchaseOrderRequest request) {
        if (masterDataFacade.findSupplier(request.supplierId()).isEmpty()) {
            throw new AppException(ErrorCode.RESOURCE_NOT_FOUND, "Supplier not found: " + request.supplierId());
        }
        if (masterDataFacade.findWarehouse(request.warehouseId()).isEmpty()) {
            throw new AppException(ErrorCode.RESOURCE_NOT_FOUND, "Warehouse not found: " + request.warehouseId());
        }
        Set<UUID> seen = new HashSet<>();
        for (PoLineRequest line : request.lines()) {
            if (!seen.add(line.productId())) {
                throw new AppException(ErrorCode.VALIDATION_ERROR, "Duplicate product in purchase order lines",
                        List.of(new AppException.FieldIssue("lines", "Each product may appear only once")));
            }
            if (masterDataFacade.findProduct(line.productId()).isEmpty()) {
                throw new AppException(ErrorCode.RESOURCE_NOT_FOUND, "Product not found: " + line.productId());
            }
        }
    }

    private List<PurchaseOrderLine> buildLines(List<PoLineRequest> requests) {
        List<PurchaseOrderLine> lines = new ArrayList<>();
        for (PoLineRequest request : requests) {
            lines.add(new PurchaseOrderLine(request.productId(), request.orderedQty(), request.unitPrice(),
                    request.discountRate(), request.taxRate()));
        }
        return lines;
    }

    PurchaseOrderResponse toResponse(PurchaseOrder order) {
        SupplierInfo supplier = masterDataFacade.findSupplier(order.getSupplierId()).orElse(null);
        WarehouseInfo warehouse = masterDataFacade.findWarehouse(order.getWarehouseId()).orElse(null);
        Set<UUID> productIds = new HashSet<>();
        order.getLines().forEach(line -> productIds.add(line.getProductId()));
        Map<UUID, ProductInfo> products = masterDataFacade.findProducts(productIds);

        List<PoLineResponse> lines = order.getLines().stream()
                .map(line -> {
                    ProductInfo product = products.get(line.getProductId());
                    return new PoLineResponse(line.getId(), line.getProductId(),
                            product != null ? product.sku() : null,
                            product != null ? product.name() : null,
                            product != null ? product.uomCode() : null,
                            line.getOrderedQty(), line.getReceivedQty(), line.getUnitPrice(),
                            line.getDiscountRate(), line.getTaxRate(), line.getLineTotal());
                })
                .toList();

        return new PurchaseOrderResponse(order.getId(), order.getPoNo(), order.getPrId(),
                order.getSupplierId(), supplier != null ? supplier.name() : null,
                order.getWarehouseId(), warehouse != null ? warehouse.code() : null,
                order.getOrderDate(), order.getExpectedDate(), order.getStatus().name(),
                order.getSubtotal(), order.getDiscountAmount(), order.getTaxAmount(), order.getTotalAmount(),
                order.getNotes(), order.getApprovedBy(), order.getApprovedAt(), order.getVersion(), lines);
    }

    private Map<String, Object> snapshot(PurchaseOrder order) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("poNo", order.getPoNo());
        snapshot.put("status", order.getStatus().name());
        snapshot.put("supplierId", order.getSupplierId());
        snapshot.put("warehouseId", order.getWarehouseId());
        snapshot.put("subtotal", order.getSubtotal().toPlainString());
        snapshot.put("taxAmount", order.getTaxAmount().toPlainString());
        snapshot.put("totalAmount", order.getTotalAmount().toPlainString());
        return snapshot;
    }

    /** Convenience for callers that need the PO line request list from existing values. */
    static BigDecimal scale4(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value.setScale(4, java.math.RoundingMode.HALF_UP);
    }

    static LocalDate today() {
        return LocalDate.now();
    }
}
