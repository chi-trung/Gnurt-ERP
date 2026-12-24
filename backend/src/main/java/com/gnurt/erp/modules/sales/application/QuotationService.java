package com.gnurt.erp.modules.sales.application;

import com.gnurt.erp.modules.masterdata.api.MasterDataDtosFacade.CustomerInfo;
import com.gnurt.erp.modules.masterdata.api.MasterDataDtosFacade.ProductInfo;
import com.gnurt.erp.modules.masterdata.api.MasterDataFacade;
import com.gnurt.erp.modules.sales.api.dto.SalesDtos.ConvertQuotationRequest;
import com.gnurt.erp.modules.sales.api.dto.SalesDtos.QuotationLineRequest;
import com.gnurt.erp.modules.sales.api.dto.SalesDtos.QuotationLineResponse;
import com.gnurt.erp.modules.sales.api.dto.SalesDtos.QuotationResponse;
import com.gnurt.erp.modules.sales.api.dto.SalesDtos.SalesOrderLineRequest;
import com.gnurt.erp.modules.sales.api.dto.SalesDtos.SalesOrderResponse;
import com.gnurt.erp.modules.sales.api.dto.SalesDtos.SaveQuotationRequest;
import com.gnurt.erp.modules.sales.api.dto.SalesDtos.SaveSalesOrderRequest;
import com.gnurt.erp.modules.sales.domain.Quotation;
import com.gnurt.erp.modules.sales.domain.QuotationLine;
import com.gnurt.erp.modules.sales.domain.QuotationStatus;
import com.gnurt.erp.modules.sales.infrastructure.QuotationRepository;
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
 * Sales Quotations (docs/02-business-flows.md §2.4, docs/design/issue-11-sales-qt-so-api.md).
 */
@Service
public class QuotationService {

    private final QuotationRepository quotationRepository;
    private final SalesOrderService salesOrderService;
    private final MasterDataFacade masterDataFacade;
    private final DocumentSequenceService documentSequenceService;
    private final ApplicationEventPublisher events;

    public QuotationService(QuotationRepository quotationRepository,
                            SalesOrderService salesOrderService,
                            MasterDataFacade masterDataFacade,
                            DocumentSequenceService documentSequenceService,
                            ApplicationEventPublisher events) {
        this.quotationRepository = quotationRepository;
        this.salesOrderService = salesOrderService;
        this.masterDataFacade = masterDataFacade;
        this.documentSequenceService = documentSequenceService;
        this.events = events;
    }

    @Transactional(readOnly = true)
    public PageResponse<QuotationResponse> list(String search, QuotationStatus status, Pageable pageable) {
        Specification<Quotation> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (search != null && !search.isBlank()) {
                predicates.add(cb.like(cb.lower(root.get("qtNo")),
                        "%" + search.trim().toLowerCase(Locale.ROOT) + "%"));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        Page<Quotation> page = quotationRepository.findAll(spec, pageable);
        return PageResponse.of(page, this::toResponse);
    }

    @Transactional(readOnly = true)
    public QuotationResponse get(UUID id) {
        return toResponse(findQuotation(id));
    }

    @Transactional
    public QuotationResponse create(SaveQuotationRequest request, UUID actorId) {
        validateRequest(request);
        Quotation quotation = new Quotation(
                documentSequenceService.nextNumber(DocumentType.SALES_QUOTATION),
                request.customerId(), actorId, request.quoteDate(), request.validUntil(), request.notes());
        quotation.replaceLines(buildLines(request.lines()));
        Quotation saved = quotationRepository.save(quotation);
        events.publishEvent(AuditLogEvent.of("QUOTATION_CREATE", "QUOTATION", saved.getId(),
                saved.getQtNo(), null, snapshot(saved)));
        return toResponse(saved);
    }

    @Transactional
    public QuotationResponse update(UUID id, SaveQuotationRequest request) {
        Quotation quotation = findQuotation(id);
        if (!quotation.getStatus().canEdit()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Quotation can only be edited in DRAFT (status " + quotation.getStatus() + ")");
        }
        validateRequest(request);
        quotation.update(request.customerId(), request.validUntil(), request.notes());
        quotation.replaceLines(List.of());
        quotationRepository.saveAndFlush(quotation);
        quotation.replaceLines(buildLines(request.lines()));
        quotationRepository.saveAndFlush(quotation);
        events.publishEvent(AuditLogEvent.of("QUOTATION_UPDATE", "QUOTATION", quotation.getId(),
                quotation.getQtNo(), null, snapshot(quotation)));
        return toResponse(quotation);
    }

    @Transactional
    public QuotationResponse send(UUID id) {
        Quotation quotation = findQuotation(id);
        quotation.send();
        quotationRepository.saveAndFlush(quotation);
        events.publishEvent(AuditLogEvent.of("QUOTATION_SEND", "QUOTATION", quotation.getId(),
                quotation.getQtNo(), null, snapshot(quotation)));
        return toResponse(quotation);
    }

    @Transactional
    public QuotationResponse accept(UUID id) {
        Quotation quotation = findQuotation(id);
        quotation.accept();
        quotationRepository.saveAndFlush(quotation);
        events.publishEvent(AuditLogEvent.of("QUOTATION_ACCEPT", "QUOTATION", quotation.getId(),
                quotation.getQtNo(), null, snapshot(quotation)));
        return toResponse(quotation);
    }

    @Transactional
    public QuotationResponse reject(UUID id) {
        Quotation quotation = findQuotation(id);
        quotation.reject();
        quotationRepository.saveAndFlush(quotation);
        events.publishEvent(AuditLogEvent.of("QUOTATION_REJECT", "QUOTATION", quotation.getId(),
                quotation.getQtNo(), null, snapshot(quotation)));
        return toResponse(quotation);
    }

    @Transactional
    public QuotationResponse cancel(UUID id) {
        Quotation quotation = findQuotation(id);
        quotation.cancel();
        quotationRepository.saveAndFlush(quotation);
        events.publishEvent(AuditLogEvent.of("QUOTATION_CANCEL", "QUOTATION", quotation.getId(),
                quotation.getQtNo(), null, snapshot(quotation)));
        return toResponse(quotation);
    }

    /** Converts an ACCEPTED quotation into a DRAFT sales order. */
    @Transactional
    public SalesOrderResponse convertToSo(UUID id, ConvertQuotationRequest request, UUID actorId) {
        Quotation quotation = findQuotation(id);
        if (!quotation.getStatus().canConvert()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Only ACCEPTED quotations can be converted to a sales order (status "
                            + quotation.getStatus() + ")");
        }
        List<SalesOrderLineRequest> soLines = quotation.getLines().stream()
                .map(line -> new SalesOrderLineRequest(line.getProductId(), line.getQty(), line.getUnitPrice(),
                        line.getDiscountRate(), line.getTaxRate()))
                .toList();
        LocalDate orderDate = request.orderDate() != null ? request.orderDate() : LocalDate.now();
        SalesOrderResponse order = salesOrderService.create(new SaveSalesOrderRequest(
                quotation.getCustomerId(), request.warehouseId(), orderDate,
                request.expectedDeliveryDate(),
                request.notes() != null ? request.notes() : quotation.getNotes(),
                soLines, null), actorId, quotation.getId());
        quotation.markConvertedToSo();
        quotationRepository.saveAndFlush(quotation);
        events.publishEvent(AuditLogEvent.of("QUOTATION_CONVERT", "QUOTATION", quotation.getId(),
                quotation.getQtNo(), null, snapshot(quotation)));
        return order;
    }

    // ---------------------------------------------------------------- helpers

    private Quotation findQuotation(UUID id) {
        return quotationRepository.findWithLinesById(id)
                .orElseThrow(() -> new AppException(ErrorCode.RESOURCE_NOT_FOUND, "Quotation not found: " + id));
    }

    private void validateRequest(SaveQuotationRequest request) {
        if (masterDataFacade.findCustomer(request.customerId()).isEmpty()) {
            throw new AppException(ErrorCode.RESOURCE_NOT_FOUND, "Customer not found: " + request.customerId());
        }
        Set<UUID> seen = new HashSet<>();
        for (QuotationLineRequest line : request.lines()) {
            if (!seen.add(line.productId())) {
                throw new AppException(ErrorCode.VALIDATION_ERROR, "Duplicate product in quotation lines",
                        List.of(new AppException.FieldIssue("lines", "Each product may appear only once")));
            }
            if (masterDataFacade.findProduct(line.productId()).isEmpty()) {
                throw new AppException(ErrorCode.RESOURCE_NOT_FOUND, "Product not found: " + line.productId());
            }
        }
    }

    private List<QuotationLine> buildLines(List<QuotationLineRequest> requests) {
        List<QuotationLine> lines = new ArrayList<>();
        for (QuotationLineRequest request : requests) {
            lines.add(new QuotationLine(request.productId(), request.qty(), request.unitPrice(),
                    request.discountRate(), request.taxRate()));
        }
        return lines;
    }

    private QuotationResponse toResponse(Quotation quotation) {
        CustomerInfo customer = masterDataFacade.findCustomer(quotation.getCustomerId()).orElse(null);
        Set<UUID> productIds = new HashSet<>();
        quotation.getLines().forEach(line -> productIds.add(line.getProductId()));
        Map<UUID, ProductInfo> products = masterDataFacade.findProducts(productIds);

        List<QuotationLineResponse> lines = quotation.getLines().stream()
                .map(line -> {
                    ProductInfo product = products.get(line.getProductId());
                    return new QuotationLineResponse(line.getId(), line.getProductId(),
                            product != null ? product.sku() : null,
                            product != null ? product.name() : null,
                            line.getQty(), line.getUnitPrice(), line.getDiscountRate(),
                            line.getTaxRate(), line.getLineTotal());
                })
                .toList();

        return new QuotationResponse(quotation.getId(), quotation.getQtNo(), quotation.getCustomerId(),
                customer != null ? customer.name() : null, quotation.getSalespersonId(),
                quotation.getQuoteDate(), quotation.getValidUntil(), quotation.getStatus().name(),
                quotation.getSubtotal(), quotation.getDiscountAmount(), quotation.getTaxAmount(),
                quotation.getTotalAmount(), quotation.getNotes(), quotation.getVersion(), lines);
    }

    private Map<String, Object> snapshot(Quotation quotation) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("qtNo", quotation.getQtNo());
        snapshot.put("status", quotation.getStatus().name());
        snapshot.put("totalAmount", quotation.getTotalAmount().toPlainString());
        return snapshot;
    }
}
