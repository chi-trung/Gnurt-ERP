package com.gnurt.erp.modules.purchasing.application;

import com.gnurt.erp.modules.masterdata.api.MasterDataDtosFacade.ProductInfo;
import com.gnurt.erp.modules.masterdata.api.MasterDataDtosFacade.SupplierInfo;
import com.gnurt.erp.modules.masterdata.api.MasterDataFacade;
import com.gnurt.erp.modules.purchasing.api.dto.PurchasingDtos.PoLineRequest;
import com.gnurt.erp.modules.purchasing.api.dto.PurchasingDtos.PurchaseOrderResponse;
import com.gnurt.erp.modules.purchasing.api.dto.PurchasingDtos.SavePurchaseOrderRequest;
import com.gnurt.erp.modules.purchasing.api.dto.RfqDtos.AwardRfqRequest;
import com.gnurt.erp.modules.purchasing.api.dto.RfqDtos.AwardRfqResponse;
import com.gnurt.erp.modules.purchasing.api.dto.RfqDtos.CreateRfqRequest;
import com.gnurt.erp.modules.purchasing.api.dto.RfqDtos.RfqBidDto;
import com.gnurt.erp.modules.purchasing.api.dto.RfqDtos.RfqBidLineDto;
import com.gnurt.erp.modules.purchasing.api.dto.RfqDtos.RfqBidLineRequest;
import com.gnurt.erp.modules.purchasing.api.dto.RfqDtos.RfqComparisonDto;
import com.gnurt.erp.modules.purchasing.api.dto.RfqDtos.RfqComparisonLineCellDto;
import com.gnurt.erp.modules.purchasing.api.dto.RfqDtos.RfqComparisonLineRowDto;
import com.gnurt.erp.modules.purchasing.api.dto.RfqDtos.RfqDto;
import com.gnurt.erp.modules.purchasing.api.dto.RfqDtos.RfqLineDto;
import com.gnurt.erp.modules.purchasing.api.dto.RfqDtos.RfqLineRequest;
import com.gnurt.erp.modules.purchasing.api.dto.RfqDtos.SubmitRfqBidRequest;
import com.gnurt.erp.modules.purchasing.domain.PurchaseRequisition;
import com.gnurt.erp.modules.purchasing.domain.Rfq;
import com.gnurt.erp.modules.purchasing.domain.RfqBid;
import com.gnurt.erp.modules.purchasing.domain.RfqBidLine;
import com.gnurt.erp.modules.purchasing.domain.RfqBidStatus;
import com.gnurt.erp.modules.purchasing.domain.RfqLine;
import com.gnurt.erp.modules.purchasing.domain.RfqStatus;
import com.gnurt.erp.modules.purchasing.infrastructure.PurchaseRequisitionRepository;
import com.gnurt.erp.modules.purchasing.infrastructure.RfqRepository;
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
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * RFQ & Supplier Bid Comparison Matrix (issue #102, docs/design/issue-102-rfq-bid-comparison.md).
 */
@Service
public class RfqService {

    private static final BigDecimal SEVENTY = new BigDecimal("70");
    private static final BigDecimal THIRTY = new BigDecimal("30");
    private static final BigDecimal HUNDRED = new BigDecimal("100");

    private final RfqRepository rfqRepository;
    private final PurchaseRequisitionRepository requisitionRepository;
    private final PurchaseOrderService purchaseOrderService;
    private final MasterDataFacade masterDataFacade;
    private final DocumentSequenceService documentSequenceService;
    private final ApplicationEventPublisher events;

    public RfqService(RfqRepository rfqRepository,
                      PurchaseRequisitionRepository requisitionRepository,
                      PurchaseOrderService purchaseOrderService,
                      MasterDataFacade masterDataFacade,
                      DocumentSequenceService documentSequenceService,
                      ApplicationEventPublisher events) {
        this.rfqRepository = rfqRepository;
        this.requisitionRepository = requisitionRepository;
        this.purchaseOrderService = purchaseOrderService;
        this.masterDataFacade = masterDataFacade;
        this.documentSequenceService = documentSequenceService;
        this.events = events;
    }

    @Transactional(readOnly = true)
    public PageResponse<RfqDto> list(String search, RfqStatus status, Pageable pageable) {
        Specification<Rfq> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (search != null && !search.isBlank()) {
                String pattern = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("rfqNo")), pattern),
                        cb.like(cb.lower(root.get("title")), pattern)));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        Page<Rfq> page = rfqRepository.findAll(spec, pageable);
        return PageResponse.of(page, rfq -> toDto(rfq, true));
    }

    @Transactional(readOnly = true)
    public RfqDto get(UUID id) {
        return toDto(findRfq(id), true);
    }

    @Transactional
    public RfqDto create(CreateRfqRequest request) {
        List<RfqLineRequest> requestedLines = request.lines() == null ? List.of() : request.lines();
        List<RfqLine> lines = new ArrayList<>();

        if (requestedLines.isEmpty()) {
            if (request.prId() == null) {
                throw new AppException(ErrorCode.VALIDATION_ERROR,
                        "At least one RFQ line is required (or provide a prId to seed lines from)",
                        List.of(new AppException.FieldIssue("lines", "At least one line is required")));
            }
            PurchaseRequisition pr = requisitionRepository.findById(request.prId())
                    .orElseThrow(() -> new AppException(ErrorCode.RESOURCE_NOT_FOUND,
                            "Purchase requisition not found: " + request.prId()));
            for (var prLine : pr.getLines()) {
                ProductInfo product = masterDataFacade.findProduct(prLine.getProductId()).orElse(null);
                lines.add(new RfqLine(prLine.getProductId(), prLine.getQty(),
                        product == null ? null : product.uomCode(), prLine.getNotes()));
            }
        } else {
            for (RfqLineRequest line : requestedLines) {
                if (masterDataFacade.findProduct(line.productId()).isEmpty()) {
                    throw new AppException(ErrorCode.RESOURCE_NOT_FOUND,
                            "Product not found: " + line.productId());
                }
                lines.add(new RfqLine(line.productId(), line.qty(), line.uomCode(), line.notes()));
            }
        }
        if (lines.isEmpty()) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "At least one RFQ line is required");
        }

        Rfq rfq = new Rfq(documentSequenceService.nextNumber(DocumentType.REQUEST_FOR_QUOTATION),
                request.prId(), request.title().trim(), request.deadlineDate(), request.notes());
        lines.forEach(rfq::addLine);
        Rfq saved = rfqRepository.saveAndFlush(rfq);
        events.publishEvent(AuditLogEvent.of("RFQ_CREATE", "RFQ", saved.getId(), saved.getRfqNo(),
                null, Map.of("lines", String.valueOf(saved.getLines().size()))));
        return toDto(saved, true);
    }

    @Transactional
    public RfqBidDto submitBid(UUID rfqId, SubmitRfqBidRequest request) {
        Rfq rfq = findRfq(rfqId);
        if (rfq.getStatus() == RfqStatus.AWARDED || rfq.getStatus() == RfqStatus.CANCELLED) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Bids can no longer be submitted: RFQ is " + rfq.getStatus());
        }
        if (masterDataFacade.findSupplier(request.supplierId()).isEmpty()) {
            throw new AppException(ErrorCode.RESOURCE_NOT_FOUND,
                    "Supplier not found: " + request.supplierId());
        }
        Map<UUID, RfqLine> lineById = new HashMap<>();
        for (RfqLine line : rfq.getLines()) {
            lineById.put(line.getId(), line);
        }
        List<RfqBid> existing = new ArrayList<>(rfq.getBids());
        RfqBid bid = existing.stream()
                .filter(b -> b.getSupplierId().equals(request.supplierId()))
                .findFirst()
                .orElse(null);

        List<RfqBidLine> bidLines = new ArrayList<>();
        for (RfqBidLineRequest lineRequest : request.lines()) {
            RfqLine rfqLine = lineById.get(lineRequest.rfqLineId());
            if (rfqLine == null) {
                throw new AppException(ErrorCode.VALIDATION_ERROR,
                        "RFQ line " + lineRequest.rfqLineId() + " does not belong to this RFQ",
                        List.of(new AppException.FieldIssue("lines", "Unknown rfqLineId")));
            }
            bidLines.add(new RfqBidLine(rfqLine.getId(), lineRequest.unitPrice(),
                    lineRequest.taxRate() == null ? BigDecimal.ZERO : lineRequest.taxRate(),
                    rfqLine.getQty()));
        }

        if (bid == null) {
            bid = new RfqBid(request.supplierId(), request.currency(), request.leadTimeDays(),
                    request.paymentTerms(), request.notes());
            bid.replaceLines(bidLines);
            rfq.registerBid(bid);
        } else {
            bid.updateTerms(request.currency(), request.leadTimeDays(), request.paymentTerms(), request.notes());
            List<RfqBidLine> replacement = new ArrayList<>(bidLines);
            bid.replaceLines(List.of());
            rfqRepository.flush();
            bid.replaceLines(replacement);
        }
        recalculateScores(rfq.getBids());
        rfqRepository.flush();
        events.publishEvent(AuditLogEvent.of("RFQ_BID_SUBMIT", "RFQ_BID", bid.getId(), rfq.getRfqNo(),
                null, Map.of("supplierId", request.supplierId().toString(),
                        "totalAmount", bid.getTotalAmount().toPlainString())));
        return toBidDto(bid, rfq, rfq.getBids());
    }

    @Transactional(readOnly = true)
    public RfqComparisonDto comparison(UUID rfqId) {
        Rfq rfq = findRfq(rfqId);
        List<RfqBid> submittedBids = rfq.getBids().stream()
                .filter(b -> b.getStatus() != RfqBidStatus.REJECTED || rfq.getStatus() == RfqStatus.AWARDED)
                .toList();
        List<RfqBid> scoringBids = submittedBids.isEmpty() ? rfq.getBids() : submittedBids;
        Map<UUID, BigDecimal> scores = computeScores(rfq.getBids());
        List<RfqBid> bids = rfq.getBids();

        BigDecimal lowestTotal = bids.stream().map(RfqBid::getTotalAmount)
                .filter(total -> total.signum() > 0).min(BigDecimal::compareTo).orElse(null);
        Integer shortestLead = bids.stream().map(RfqBid::getLeadTimeDays)
                .filter(days -> days > 0).min(Integer::compareTo).orElse(null);
        UUID lowestBidId = lowestTotal == null ? null : bids.stream()
                .filter(b -> b.getTotalAmount().compareTo(lowestTotal) == 0)
                .map(RfqBid::getId).findFirst().orElse(null);
        UUID shortestBidId = shortestLead == null ? null : bids.stream()
                .filter(b -> b.getLeadTimeDays() == shortestLead)
                .map(RfqBid::getId).findFirst().orElse(null);
        UUID recommendedBidId = bids.stream()
                .max((a, b) -> {
                    int cmp = scores.getOrDefault(a.getId(), BigDecimal.ZERO)
                            .compareTo(scores.getOrDefault(b.getId(), BigDecimal.ZERO));
                    if (cmp != 0) {
                        return cmp;
                    }
                    // tie-break on the lower total amount
                    return b.getTotalAmount().compareTo(a.getTotalAmount());
                })
                .map(RfqBid::getId).orElse(null);

        Map<UUID, BigDecimal> lowestUnitByLine = new HashMap<>();
        for (RfqLine line : rfq.getLines()) {
            BigDecimal min = null;
            for (RfqBid bid : bids) {
                for (RfqBidLine bidLine : bid.getLines()) {
                    if (bidLine.getRfqLineId().equals(line.getId())) {
                        if (min == null || bidLine.getUnitPrice().compareTo(min) < 0) {
                            min = bidLine.getUnitPrice();
                        }
                    }
                }
            }
            lowestUnitByLine.put(line.getId(), min);
        }

        List<RfqComparisonLineRowDto> lineRows = new ArrayList<>();
        Map<UUID, ProductInfo> products = productsOf(rfq);
        for (RfqLine line : rfq.getLines()) {
            ProductInfo product = products.get(line.getProductId());
            List<RfqComparisonLineCellDto> cells = new ArrayList<>();
            for (RfqBid bid : bids) {
                for (RfqBidLine bidLine : bid.getLines()) {
                    if (bidLine.getRfqLineId().equals(line.getId())) {
                        BigDecimal min = lowestUnitByLine.get(line.getId());
                        boolean lowest = min != null && bidLine.getUnitPrice().compareTo(min) == 0;
                        cells.add(new RfqComparisonLineCellDto(line.getId(), bid.getId(), bid.getSupplierId(),
                                bidLine.getUnitPrice(), bidLine.getTaxRate(), bidLine.getLineTotal(), lowest));
                    }
                }
            }
            lineRows.add(new RfqComparisonLineRowDto(line.getId(), line.getProductId(),
                    product == null ? null : product.sku(),
                    product == null ? null : product.name(),
                    line.getQty(), line.getUomCode(), lowestUnitByLine.get(line.getId()), cells));
        }

        List<RfqBidDto> bidDtos = bids.stream()
                .map(bid -> toBidDto(bid, rfq, scoringBids))
                .toList();

        return new RfqComparisonDto(rfq.getId(), rfq.getRfqNo(), rfq.getTitle(), rfq.getStatus().name(),
                rfq.getDeadlineDate(), prNoOf(rfq), rfq.getAwardedBidId(), poNoOf(rfq),
                lowestBidId, shortestBidId, recommendedBidId, bidDtos, lineRows);
    }

    @Transactional
    public AwardRfqResponse award(UUID rfqId, AwardRfqRequest request) {
        Rfq rfq = findRfq(rfqId);
        RfqBid awarded = rfq.getBids().stream()
                .filter(b -> b.getId().equals(request.bidId()))
                .findFirst()
                .orElseThrow(() -> new AppException(ErrorCode.RESOURCE_NOT_FOUND,
                        "Bid " + request.bidId() + " does not belong to RFQ " + rfq.getRfqNo()));
        if (awarded.getStatus() == RfqBidStatus.REJECTED) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION, "A rejected bid cannot be awarded");
        }
        Map<UUID, RfqLine> lineById = new HashMap<>();
        for (RfqLine line : rfq.getLines()) {
            lineById.put(line.getId(), line);
        }
        List<PoLineRequest> poLines = new ArrayList<>();
        for (RfqBidLine bidLine : awarded.getLines()) {
            RfqLine rfqLine = lineById.get(bidLine.getRfqLineId());
            if (rfqLine == null) {
                continue;
            }
            poLines.add(new PoLineRequest(rfqLine.getProductId(), rfqLine.getQty(),
                    bidLine.getUnitPrice(), BigDecimal.ZERO, bidLine.getTaxRate()));
        }
        if (poLines.isEmpty()) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "The awarded bid has no lines");
        }
        PurchaseOrderResponse po = purchaseOrderService.create(new SavePurchaseOrderRequest(
                null, awarded.getSupplierId(), request.warehouseId(), LocalDate.now(),
                LocalDate.now().plusDays(Math.max(awarded.getLeadTimeDays(), 1)),
                "Created from RFQ " + rfq.getRfqNo(), poLines, null));

        rfq.getBids().forEach(bid -> {
            if (bid.getId().equals(awarded.getId())) {
                bid.markAwarded();
            } else {
                bid.markRejected();
            }
        });
        rfq.award(awarded.getId(), po.id());
        rfqRepository.flush();
        events.publishEvent(AuditLogEvent.of("RFQ_AWARD", "RFQ", rfq.getId(), rfq.getRfqNo(), null,
                Map.of("bidId", awarded.getId().toString(), "poNo", po.poNo())));
        return new AwardRfqResponse(rfq.getId(), rfq.getRfqNo(), awarded.getId(), po.id(), po.poNo(),
                rfq.getStatus().name());
    }

    // ---------------------------------------------------------------- helpers

    private Rfq findRfq(UUID id) {
        return rfqRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.RESOURCE_NOT_FOUND,
                        "RFQ not found: " + id));
    }

    private void recalculateScores(List<RfqBid> bids) {
        Map<UUID, BigDecimal> scores = computeScores(bids);
        for (RfqBid bid : bids) {
            bid.setScore(scores.get(bid.getId()));
        }
    }

    /** Weighted score: 70% price competitiveness + 30% lead time competitiveness (0-100). */
    private Map<UUID, BigDecimal> computeScores(List<RfqBid> bids) {
        Map<UUID, BigDecimal> scores = new LinkedHashMap<>();
        if (bids.isEmpty()) {
            return scores;
        }
        BigDecimal minTotal = bids.stream().map(RfqBid::getTotalAmount)
                .filter(total -> total.signum() > 0).min(BigDecimal::compareTo).orElse(null);
        Integer minLead = bids.stream().map(RfqBid::getLeadTimeDays)
                .filter(days -> days > 0).min(Integer::compareTo).orElse(null);
        for (RfqBid bid : bids) {
            BigDecimal priceScore;
            if (bid.getTotalAmount().signum() <= 0 || minTotal == null) {
                priceScore = HUNDRED;
            } else {
                priceScore = minTotal.multiply(HUNDRED)
                        .divide(bid.getTotalAmount(), 6, RoundingMode.HALF_UP);
            }
            BigDecimal leadScore;
            if (bid.getLeadTimeDays() <= 0 || minLead == null) {
                leadScore = HUNDRED;
            } else {
                leadScore = BigDecimal.valueOf(minLead).multiply(HUNDRED)
                        .divide(BigDecimal.valueOf(bid.getLeadTimeDays()), 6, RoundingMode.HALF_UP);
            }
            BigDecimal score = priceScore.multiply(SEVENTY).add(leadScore.multiply(THIRTY))
                    .divide(HUNDRED, 4, RoundingMode.HALF_UP);
            scores.put(bid.getId(), score);
        }
        return scores;
    }

    private Map<UUID, ProductInfo> productsOf(Rfq rfq) {
        List<UUID> ids = rfq.getLines().stream().map(RfqLine::getProductId).toList();
        return masterDataFacade.findProducts(ids);
    }

    private String prNoOf(Rfq rfq) {
        if (rfq.getPrId() == null) {
            return null;
        }
        return requisitionRepository.findById(rfq.getPrId()).map(pr -> pr.getPrNo()).orElse(null);
    }

    private String poNoOf(Rfq rfq) {
        if (rfq.getAwardedPoId() == null) {
            return null;
        }
        return purchaseOrderService.get(rfq.getAwardedPoId()).poNo();
    }

    private RfqDto toDto(Rfq rfq, boolean includeDetails) {
        Map<UUID, ProductInfo> products = productsOf(rfq);
        String prNo = prNoOf(rfq);
        String poNo = poNoOf(rfq);
        List<RfqLineDto> lineDtos = rfq.getLines().stream()
                .map(line -> {
                    ProductInfo product = products.get(line.getProductId());
                    return new RfqLineDto(line.getId(), line.getProductId(),
                            product == null ? null : product.sku(),
                            product == null ? null : product.name(),
                            line.getQty(), line.getUomCode(), line.getNotes());
                })
                .toList();
        List<RfqBidDto> bidDtos = includeDetails
                ? rfq.getBids().stream().map(bid -> toBidDto(bid, rfq, rfq.getBids())).toList()
                : List.of();
        return new RfqDto(rfq.getId(), rfq.getRfqNo(), rfq.getPrId(), prNo, rfq.getTitle(),
                rfq.getDeadlineDate(), rfq.getStatus().name(), rfq.getAwardedBidId(),
                rfq.getAwardedPoId(), poNo, rfq.getNotes(), rfq.getBids().size(),
                rfq.getLines().size(), rfq.getVersion(), lineDtos, bidDtos);
    }

    private RfqBidDto toBidDto(RfqBid bid, Rfq rfq, List<RfqBid> peers) {
        Map<UUID, ProductInfo> products = productsOf(rfq);
        SupplierInfo supplier = masterDataFacade.findSupplier(bid.getSupplierId()).orElse(null);
        Map<UUID, BigDecimal> scores = computeScores(rfq.getBids());
        BigDecimal lowestTotal = peers.stream().map(RfqBid::getTotalAmount)
                .filter(total -> total.signum() > 0).min(BigDecimal::compareTo).orElse(null);
        Integer shortestLead = peers.stream().map(RfqBid::getLeadTimeDays)
                .filter(days -> days > 0).min(Integer::compareTo).orElse(null);

        Map<UUID, BigDecimal> lowestUnitByLine = new HashMap<>();
        for (RfqLine line : rfq.getLines()) {
            BigDecimal min = null;
            for (RfqBid peer : rfq.getBids()) {
                for (RfqBidLine peerLine : peer.getLines()) {
                    if (peerLine.getRfqLineId().equals(line.getId())
                            && (min == null || peerLine.getUnitPrice().compareTo(min) < 0)) {
                        min = peerLine.getUnitPrice();
                    }
                }
            }
            lowestUnitByLine.put(line.getId(), min);
        }
        List<RfqBidLineDto> lineDtos = bid.getLines().stream()
                .map(line -> {
                    BigDecimal min = lowestUnitByLine.get(line.getRfqLineId());
                    boolean lowest = min != null && line.getUnitPrice().compareTo(min) == 0;
                    return new RfqBidLineDto(line.getId(), line.getRfqLineId(), line.getUnitPrice(),
                            line.getTaxRate(), line.getLineTotal(), lowest);
                })
                .toList();
        boolean isLowestTotal = lowestTotal != null && bid.getTotalAmount().compareTo(lowestTotal) == 0;
        boolean isShortestLead = shortestLead != null && bid.getLeadTimeDays() == shortestLead;
        return new RfqBidDto(bid.getId(), rfq.getId(), bid.getSupplierId(),
                supplier == null ? null : supplier.code(),
                supplier == null ? null : supplier.name(),
                bid.getCurrency(), bid.getLeadTimeDays(), bid.getPaymentTerms(), bid.getStatus().name(),
                bid.getTotalAmount(), scores.get(bid.getId()), bid.getNotes(),
                isShortestLead, isLowestTotal, lineDtos);
    }
}
