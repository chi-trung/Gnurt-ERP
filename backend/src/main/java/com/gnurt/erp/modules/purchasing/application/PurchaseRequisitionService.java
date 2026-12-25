package com.gnurt.erp.modules.purchasing.application;

import com.gnurt.erp.modules.identity.api.IdentityFacade;
import com.gnurt.erp.modules.masterdata.api.MasterDataDtosFacade.ProductInfo;
import com.gnurt.erp.modules.masterdata.api.MasterDataFacade;
import com.gnurt.erp.modules.purchasing.api.dto.PurchasingDtos.ConvertRequisitionRequest;
import com.gnurt.erp.modules.purchasing.api.dto.PurchasingDtos.PoLineRequest;
import com.gnurt.erp.modules.purchasing.api.dto.PurchasingDtos.PurchaseOrderResponse;
import com.gnurt.erp.modules.purchasing.api.dto.PurchasingDtos.RequisitionLineRequest;
import com.gnurt.erp.modules.purchasing.api.dto.PurchasingDtos.RequisitionLineResponse;
import com.gnurt.erp.modules.purchasing.api.dto.PurchasingDtos.RequisitionResponse;
import com.gnurt.erp.modules.purchasing.api.dto.PurchasingDtos.SavePurchaseOrderRequest;
import com.gnurt.erp.modules.purchasing.api.dto.PurchasingDtos.SaveRequisitionRequest;
import com.gnurt.erp.modules.purchasing.domain.PrStatus;
import com.gnurt.erp.modules.purchasing.domain.PurchaseRequisition;
import com.gnurt.erp.modules.purchasing.domain.PurchaseRequisitionLine;
import com.gnurt.erp.modules.purchasing.infrastructure.PurchaseRequisitionRepository;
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
 * Purchase Requisition API service (docs/design/issue-8-purchasing-pr-po-api.md).
 */
@Service
public class PurchaseRequisitionService {

    private final PurchaseRequisitionRepository requisitionRepository;
    private final PurchaseOrderService purchaseOrderService;
    private final MasterDataFacade masterDataFacade;
    private final IdentityFacade identityFacade;
    private final DocumentSequenceService documentSequenceService;
    private final ApplicationEventPublisher events;

    private final ApprovalEngineFacade approvalEngineFacade;

    public PurchaseRequisitionService(PurchaseRequisitionRepository requisitionRepository,
                                      PurchaseOrderService purchaseOrderService,
                                      MasterDataFacade masterDataFacade,
                                      IdentityFacade identityFacade,
                                      DocumentSequenceService documentSequenceService,
                                      ApplicationEventPublisher events,
                                      ApprovalEngineFacade approvalEngineFacade) {
        this.requisitionRepository = requisitionRepository;
        this.purchaseOrderService = purchaseOrderService;
        this.masterDataFacade = masterDataFacade;
        this.identityFacade = identityFacade;
        this.documentSequenceService = documentSequenceService;
        this.events = events;
        this.approvalEngineFacade = approvalEngineFacade;
    }

    @Transactional(readOnly = true)
    public PageResponse<RequisitionResponse> list(String search, PrStatus status, Pageable pageable) {
        Specification<PurchaseRequisition> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (search != null && !search.isBlank()) {
                predicates.add(cb.like(cb.lower(root.get("prNo")),
                        "%" + search.trim().toLowerCase(Locale.ROOT) + "%"));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        Page<PurchaseRequisition> page = requisitionRepository.findAll(spec, pageable);
        return PageResponse.of(page, this::toResponse);
    }

    @Transactional(readOnly = true)
    public RequisitionResponse get(UUID id) {
        return toResponse(findRequisition(id));
    }

    @Transactional
    public RequisitionResponse create(SaveRequisitionRequest request, UUID requesterId, UUID actorBranchId) {
        validateLines(request.lines());
        UUID branchId = request.branchId() != null ? request.branchId() : actorBranchId;
        PurchaseRequisition requisition = new PurchaseRequisition(
                documentSequenceService.nextNumber(DocumentType.PURCHASE_REQUISITION),
                branchId, requesterId, request.requestDate(), request.neededDate(), request.notes());
        requisition.replaceLines(buildLines(request.lines()));
        PurchaseRequisition saved = requisitionRepository.save(requisition);
        events.publishEvent(AuditLogEvent.of("PURCHASE_REQUISITION_CREATE", "PURCHASE_REQUISITION",
                saved.getId(), saved.getPrNo(), null, snapshot(saved)));
        return toResponse(saved);
    }

    @Transactional
    public RequisitionResponse update(UUID id, SaveRequisitionRequest request) {
        PurchaseRequisition requisition = findRequisition(id);
        if (!requisition.getStatus().canEdit()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Purchase requisition can only be edited in DRAFT or REJECTED (status "
                            + requisition.getStatus() + ")");
        }
        validateLines(request.lines());
        Map<String, Object> before = snapshot(requisition);
        requisition.update(request.branchId(), request.neededDate(), request.notes());
        requisition.replaceLines(List.of());
        requisitionRepository.saveAndFlush(requisition);
        requisition.replaceLines(buildLines(request.lines()));
        requisitionRepository.saveAndFlush(requisition);
        events.publishEvent(AuditLogEvent.of("PURCHASE_REQUISITION_UPDATE", "PURCHASE_REQUISITION",
                requisition.getId(), requisition.getPrNo(), before, snapshot(requisition)));
        return toResponse(requisition);
    }

    @Transactional
    public RequisitionResponse submit(UUID id) {
        PurchaseRequisition requisition = findRequisition(id);
        requisition.submit();
        requisitionRepository.saveAndFlush(requisition);
        approvalEngineFacade.initiate("PR", requisition.getId(), requisition.getPrNo(),
                requisition.totalEstimatedAmount());
        events.publishEvent(AuditLogEvent.of("PURCHASE_REQUISITION_SUBMIT", "PURCHASE_REQUISITION",
                requisition.getId(), requisition.getPrNo(), null, snapshot(requisition)));
        return toResponse(requisition);
    }

    @Transactional
    public RequisitionResponse approve(UUID id, UUID actorId) {
        PurchaseRequisition requisition = findRequisition(id);
        requisition.approve(actorId);
        requisitionRepository.saveAndFlush(requisition);
        events.publishEvent(AuditLogEvent.of("PURCHASE_REQUISITION_APPROVE", "PURCHASE_REQUISITION",
                requisition.getId(), requisition.getPrNo(), null, snapshot(requisition)));
        return toResponse(requisition);
    }

    @Transactional
    public RequisitionResponse reject(UUID id, UUID actorId, String reason) {
        PurchaseRequisition requisition = findRequisition(id);
        requisition.reject(actorId, reason);
        requisitionRepository.saveAndFlush(requisition);
        Map<String, Object> after = snapshot(requisition);
        after.put("reason", reason);
        events.publishEvent(AuditLogEvent.of("PURCHASE_REQUISITION_REJECT", "PURCHASE_REQUISITION",
                requisition.getId(), requisition.getPrNo(), null, after));
        return toResponse(requisition);
    }

    @Transactional
    public RequisitionResponse cancel(UUID id) {
        PurchaseRequisition requisition = findRequisition(id);
        requisition.cancel();
        requisitionRepository.saveAndFlush(requisition);
        events.publishEvent(AuditLogEvent.of("PURCHASE_REQUISITION_CANCEL", "PURCHASE_REQUISITION",
                requisition.getId(), requisition.getPrNo(), null, snapshot(requisition)));
        return toResponse(requisition);
    }

    /** Converts an APPROVED requisition into a DRAFT purchase order and marks it CONVERTED_TO_PO. */
    @Transactional
    public PurchaseOrderResponse convertToPo(UUID id, ConvertRequisitionRequest request) {
        PurchaseRequisition requisition = findRequisition(id);
        if (!requisition.getStatus().canConvert()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Only APPROVED requisitions can be converted to a purchase order (status "
                            + requisition.getStatus() + ")");
        }
        List<PoLineRequest> poLines = requisition.getLines().stream()
                .map(line -> new PoLineRequest(line.getProductId(), line.getQty(), line.getEstimatedPrice(),
                        BigDecimal.ZERO, BigDecimal.ZERO))
                .toList();
        LocalDate orderDate = request.orderDate() != null ? request.orderDate() : LocalDate.now();
        PurchaseOrderResponse po = purchaseOrderService.create(new SavePurchaseOrderRequest(
                requisition.getId(), request.supplierId(), request.warehouseId(), orderDate,
                request.expectedDate(), request.notes() != null ? request.notes() : requisition.getNotes(),
                poLines, null));
        requisition.markConvertedToPo();
        requisitionRepository.saveAndFlush(requisition);
        events.publishEvent(AuditLogEvent.of("PURCHASE_REQUISITION_CONVERT", "PURCHASE_REQUISITION",
                requisition.getId(), requisition.getPrNo(), null, snapshot(requisition)));
        return po;
    }

    // ---------------------------------------------------------------- helpers

    private PurchaseRequisition findRequisition(UUID id) {
        return requisitionRepository.findWithLinesById(id)
                .orElseThrow(() -> new AppException(ErrorCode.RESOURCE_NOT_FOUND,
                        "Purchase requisition not found: " + id));
    }

    private void validateLines(List<RequisitionLineRequest> lines) {
        Set<UUID> seen = new HashSet<>();
        for (RequisitionLineRequest line : lines) {
            if (!seen.add(line.productId())) {
                throw new AppException(ErrorCode.VALIDATION_ERROR, "Duplicate product in requisition lines",
                        List.of(new AppException.FieldIssue("lines", "Each product may appear only once")));
            }
            if (masterDataFacade.findProduct(line.productId()).isEmpty()) {
                throw new AppException(ErrorCode.RESOURCE_NOT_FOUND, "Product not found: " + line.productId());
            }
        }
    }

    private List<PurchaseRequisitionLine> buildLines(List<RequisitionLineRequest> requests) {
        List<PurchaseRequisitionLine> lines = new ArrayList<>();
        for (RequisitionLineRequest request : requests) {
            lines.add(new PurchaseRequisitionLine(request.productId(), request.qty(),
                    request.estimatedPrice() == null ? BigDecimal.ZERO
                            : request.estimatedPrice().setScale(4, RoundingMode.HALF_UP),
                    request.notes()));
        }
        return lines;
    }

    private RequisitionResponse toResponse(PurchaseRequisition requisition) {
        String branchCode = requisition.getBranchId() == null ? null
                : identityFacade.findBranch(requisition.getBranchId()).map(b -> b.code()).orElse(null);
        String requesterName = requisition.getRequesterId() == null ? null
                : identityFacade.findUserFullName(requisition.getRequesterId()).orElse(null);
        Set<UUID> productIds = new HashSet<>();
        requisition.getLines().forEach(line -> productIds.add(line.getProductId()));
        Map<UUID, ProductInfo> products = masterDataFacade.findProducts(productIds);

        List<RequisitionLineResponse> lines = requisition.getLines().stream()
                .map(line -> {
                    ProductInfo product = products.get(line.getProductId());
                    return new RequisitionLineResponse(line.getId(), line.getProductId(),
                            product != null ? product.sku() : null,
                            product != null ? product.name() : null,
                            line.getQty(), line.getEstimatedPrice(), line.getNotes());
                })
                .toList();

        return new RequisitionResponse(requisition.getId(), requisition.getPrNo(),
                requisition.getBranchId(), branchCode, requisition.getRequesterId(), requesterName,
                requisition.getRequestDate(), requisition.getNeededDate(), requisition.totalEstimatedAmount(),
                requisition.getStatus().name(), requisition.getNotes(), requisition.getApprovedBy(),
                requisition.getApprovedAt(), requisition.getVersion(), lines);
    }

    private Map<String, Object> snapshot(PurchaseRequisition requisition) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("prNo", requisition.getPrNo());
        snapshot.put("status", requisition.getStatus().name());
        snapshot.put("requestDate", requisition.getRequestDate() == null ? null
                : requisition.getRequestDate().toString());
        snapshot.put("totalEstimatedAmount", requisition.totalEstimatedAmount().toPlainString());
        return snapshot;
    }
}
