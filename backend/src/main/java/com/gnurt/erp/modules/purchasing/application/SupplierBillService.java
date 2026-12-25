package com.gnurt.erp.modules.purchasing.application;

import com.gnurt.erp.modules.accounting.api.AccountingFacade;
import com.gnurt.erp.modules.accounting.api.dto.AccountingFacadeDtos.JournalEntryCommand;
import com.gnurt.erp.modules.accounting.api.dto.AccountingFacadeDtos.JournalEntryResult;
import com.gnurt.erp.modules.accounting.api.dto.AccountingFacadeDtos.JournalLineCommand;
import com.gnurt.erp.modules.accounting.domain.JournalSourceType;
import com.gnurt.erp.modules.masterdata.api.MasterDataDtosFacade.SupplierInfo;
import com.gnurt.erp.modules.masterdata.api.MasterDataFacade;
import com.gnurt.erp.modules.purchasing.api.dto.BillDtos.BillLineRequest;
import com.gnurt.erp.modules.purchasing.api.dto.BillDtos.BillLineResponse;
import com.gnurt.erp.modules.purchasing.api.dto.BillDtos.BillResponse;
import com.gnurt.erp.modules.purchasing.api.dto.BillDtos.PostBillRequest;
import com.gnurt.erp.modules.purchasing.api.dto.BillDtos.SaveBillRequest;
import com.gnurt.erp.modules.purchasing.api.dto.BillDtos.ThreeWayMatchResponse;
import com.gnurt.erp.modules.purchasing.domain.BillStatus;
import com.gnurt.erp.modules.purchasing.domain.SupplierBill;
import com.gnurt.erp.modules.purchasing.domain.SupplierBillLine;
import com.gnurt.erp.modules.purchasing.infrastructure.PurchaseOrderRepository;
import com.gnurt.erp.modules.purchasing.infrastructure.SupplierBillRepository;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Supplier Bills: posting posts DR 2020 GRNI + DR 1310 Input VAT / CR 2010 Accounts Payable
 * through the accounting facade (docs/design/issue-25-grn-supplier-bill-api.md §3).
 */
@Service
public class SupplierBillService {

    private static final String ACCOUNT_GRNI = "2020";
    private static final String ACCOUNT_INPUT_VAT = "1310";
    private static final String ACCOUNT_AP = "2010";

    private final SupplierBillRepository billRepository;
    private final PurchaseOrderRepository orderRepository;
    private final AccountingFacade accountingFacade;
    private final MasterDataFacade masterDataFacade;
    private final DocumentSequenceService documentSequenceService;
    private final ApplicationEventPublisher events;
    private final ThreeWayMatchService threeWayMatchService;

    public SupplierBillService(SupplierBillRepository billRepository,
                               PurchaseOrderRepository orderRepository,
                               AccountingFacade accountingFacade,
                               MasterDataFacade masterDataFacade,
                               DocumentSequenceService documentSequenceService,
                               ApplicationEventPublisher events,
                               ThreeWayMatchService threeWayMatchService) {
        this.billRepository = billRepository;
        this.orderRepository = orderRepository;
        this.accountingFacade = accountingFacade;
        this.masterDataFacade = masterDataFacade;
        this.documentSequenceService = documentSequenceService;
        this.events = events;
        this.threeWayMatchService = threeWayMatchService;
    }

    @Transactional(readOnly = true)
    public PageResponse<BillResponse> list(String search, BillStatus status, UUID supplierId, Pageable pageable) {
        Specification<SupplierBill> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (search != null && !search.isBlank()) {
                String pattern = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("billNo")), pattern),
                        cb.like(cb.lower(root.get("supplierInvoiceRef")), pattern)));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (supplierId != null) {
                predicates.add(cb.equal(root.get("supplierId"), supplierId));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        Page<SupplierBill> page = billRepository.findAll(spec, pageable);
        return PageResponse.of(page, this::toResponse);
    }

    @Transactional(readOnly = true)
    public BillResponse get(UUID id) {
        return toResponse(findBill(id));
    }

    @Transactional
    public BillResponse create(SaveBillRequest request) {
        if (masterDataFacade.findSupplier(request.supplierId()).isEmpty()) {
            throw new AppException(ErrorCode.RESOURCE_NOT_FOUND, "Supplier not found: " + request.supplierId());
        }
        if (request.dueDate().isBefore(request.billDate())) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "Due date must be on or after the bill date",
                    List.of(new AppException.FieldIssue("dueDate", "Due date must be >= bill date")));
        }
        SupplierBill bill = new SupplierBill(
                documentSequenceService.nextNumber(DocumentType.SUPPLIER_BILL),
                request.supplierId(), request.poId(), request.grnId(),
                request.supplierInvoiceRef(), request.billDate(), request.dueDate());
        bill.replaceLines(buildLines(request.lines()));
        SupplierBill saved = billRepository.saveAndFlush(bill);
        refreshMatchStatus(saved);
        billRepository.saveAndFlush(saved);
        events.publishEvent(AuditLogEvent.of("SUPPLIER_BILL_CREATE", "SUPPLIER_BILL", saved.getId(),
                saved.getBillNo(), null, snapshot(saved)));
        return toResponse(saved);
    }

    @Transactional
    public BillResponse update(UUID id, SaveBillRequest request) {
        SupplierBill bill = findBill(id);
        if (!bill.getStatus().canEdit()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Supplier bill can only be edited in DRAFT (status " + bill.getStatus() + ")");
        }
        if (request.version() != null && request.version() != bill.getVersion()) {
            throw new AppException(ErrorCode.OPTIMISTIC_LOCK_CONFLICT,
                    "Supplier bill was modified by another user (expected version " + request.version()
                            + ", current " + bill.getVersion() + ")");
        }
        bill.update(request.billDate(), request.dueDate(), request.supplierInvoiceRef());
        bill.replaceLines(List.of());
        billRepository.saveAndFlush(bill);
        bill.replaceLines(buildLines(request.lines()));
        billRepository.saveAndFlush(bill);
        refreshMatchStatus(bill);
        billRepository.saveAndFlush(bill);
        events.publishEvent(AuditLogEvent.of("SUPPLIER_BILL_UPDATE", "SUPPLIER_BILL", bill.getId(),
                bill.getBillNo(), null, snapshot(bill)));
        return toResponse(bill);
    }

    /**
     * Posts the bill: DR 2020 GRNI Clearing (subtotal), DR 1310 Input VAT Receivable (tax),
     * CR 2010 Accounts Payable (total). Posted bills become immutable.
     */
    @Transactional
    public BillResponse post(UUID id) {
        return post(id, null, null, false);
    }

    /**
     * Posts the bill after a 3-way match (issue #101). A mismatched bill is blocked with
     * 422 THREE_WAY_MATCH_FAILED unless a user holding purchasing:bill:override supplies
     * overrideMismatch=true and a non-empty overrideReason (recorded immutably).
     */
    @Transactional
    public BillResponse post(UUID id, PostBillRequest request, UUID actorId, boolean canOverride) {
        SupplierBill bill = findBill(id);
        if (!bill.getStatus().canPost()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Cannot post a supplier bill in status " + bill.getStatus());
        }

        ThreeWayMatchResponse match = threeWayMatchService.evaluate(bill);
        boolean mismatch = !"MATCHED".equals(match.overallStatus())
                && !"UNMATCHED".equals(match.overallStatus());
        if (mismatch) {
            boolean overrideRequested = request != null && Boolean.TRUE.equals(request.overrideMismatch());
            if (!overrideRequested) {
                throw new AppException(ErrorCode.THREE_WAY_MATCH_FAILED,
                        "Supplier bill " + bill.getBillNo() + " failed 3-way matching ("
                                + match.overallStatus() + ")",
                        matchIssues(match));
            }
            if (!canOverride) {
                throw new AppException(ErrorCode.FORBIDDEN,
                        "You do not have purchasing:bill:override permission to override a 3-way mismatch");
            }
            if (request.overrideReason() == null || request.overrideReason().isBlank()) {
                throw new AppException(ErrorCode.VALIDATION_ERROR,
                        "An override reason is required to post a mismatched supplier bill",
                        List.of(new AppException.FieldIssue("overrideReason", "Override reason is required")));
            }
            bill.recordMatchOverride(request.overrideReason().trim(), actorId);
            events.publishEvent(AuditLogEvent.of("SUPPLIER_BILL_MATCH_OVERRIDE", "SUPPLIER_BILL",
                    bill.getId(), bill.getBillNo(), null,
                    Map.of("matchStatus", match.overallStatus(),
                            "reason", request.overrideReason().trim(),
                            "overriddenBy", actorId == null ? "system" : actorId.toString())));
        } else {
            bill.recordMatchStatus(match.overallStatus());
        }

        List<JournalLineCommand> journalLines = new ArrayList<>();
        if (bill.getSubtotal().signum() > 0) {
            journalLines.add(new JournalLineCommand(ACCOUNT_GRNI, "SUPPLIER", bill.getSupplierId(),
                    bill.getSubtotal(), BigDecimal.ZERO, "GRNI clearing " + bill.getBillNo()));
        }
        if (bill.getTaxAmount().signum() > 0) {
            journalLines.add(new JournalLineCommand(ACCOUNT_INPUT_VAT, "SUPPLIER", bill.getSupplierId(),
                    bill.getTaxAmount(), BigDecimal.ZERO, "Input VAT " + bill.getBillNo()));
        }
        if (bill.getTotalAmount().signum() > 0) {
            journalLines.add(new JournalLineCommand(ACCOUNT_AP, "SUPPLIER", bill.getSupplierId(),
                    BigDecimal.ZERO, bill.getTotalAmount(), "Accounts payable " + bill.getBillNo()));
        }

        UUID journalEntryId = null;
        if (journalLines.size() >= 2) {
            JournalEntryResult result = accountingFacade.postEntry(new JournalEntryCommand(
                    bill.getBillDate(), "Supplier bill " + bill.getBillNo(), JournalSourceType.BILL,
                    bill.getId(), bill.getBillNo(), journalLines));
            journalEntryId = result.entryId();
        }

        bill.post(journalEntryId);
        billRepository.saveAndFlush(bill);
        events.publishEvent(AuditLogEvent.of("SUPPLIER_BILL_POST", "SUPPLIER_BILL", bill.getId(),
                bill.getBillNo(), null, snapshot(bill)));
        return toResponse(bill);
    }

    @Transactional
    public BillResponse cancel(UUID id) {
        SupplierBill bill = findBill(id);
        bill.cancel();
        billRepository.saveAndFlush(bill);
        events.publishEvent(AuditLogEvent.of("SUPPLIER_BILL_CANCEL", "SUPPLIER_BILL", bill.getId(),
                bill.getBillNo(), null, snapshot(bill)));
        return toResponse(bill);
    }

    // ---------------------------------------------------------------- helpers

    /** Recomputes the stored 3-way match verdict for the bill list badge. */
    private void refreshMatchStatus(SupplierBill bill) {
        bill.recordMatchStatus(threeWayMatchService.evaluate(bill).overallStatus());
    }

    private List<AppException.FieldIssue> matchIssues(ThreeWayMatchResponse match) {
        List<AppException.FieldIssue> issues = new ArrayList<>();
        for (var line : match.lines()) {
            if ("QTY_VARIANCE".equals(line.lineStatus()) || "BOTH_VARIANCE".equals(line.lineStatus())) {
                issues.add(new AppException.FieldIssue("lines[" + (line.lineNo() - 1) + "].qty",
                        "Billed quantity exceeds received quantity by " + line.qtyVariance()));
            }
            if ("PRICE_VARIANCE".equals(line.lineStatus()) || "BOTH_VARIANCE".equals(line.lineStatus())) {
                issues.add(new AppException.FieldIssue("lines[" + (line.lineNo() - 1) + "].unitPrice",
                        "Price variance " + line.priceVariancePct() + "% exceeds tolerance "
                                + match.tolerancePct() + "%"));
            }
        }
        return issues;
    }

    private SupplierBill findBill(UUID id) {
        return billRepository.findWithLinesById(id)
                .orElseThrow(() -> new AppException(ErrorCode.RESOURCE_NOT_FOUND, "Supplier bill not found: " + id));
    }

    private List<SupplierBillLine> buildLines(List<BillLineRequest> requests) {
        List<SupplierBillLine> lines = new ArrayList<>();
        for (BillLineRequest request : requests) {
            lines.add(new SupplierBillLine(request.productId(), request.description().trim(),
                    request.qty(), request.unitPrice(), request.taxRate()));
        }
        return lines;
    }

    private BillResponse toResponse(SupplierBill bill) {
        SupplierInfo supplier = masterDataFacade.findSupplier(bill.getSupplierId()).orElse(null);
        String poNo = bill.getPoId() == null ? null
                : orderRepository.findById(bill.getPoId()).map(o -> o.getPoNo()).orElse(null);

        List<BillLineResponse> lines = bill.getLines().stream()
                .map(line -> new BillLineResponse(line.getId(), line.getProductId(), line.getDescription(),
                        line.getQty(), line.getUnitPrice(), line.getTaxRate(), line.getLineTotal()))
                .toList();

        return new BillResponse(bill.getId(), bill.getBillNo(), bill.getSupplierInvoiceRef(),
                bill.getSupplierId(), supplier != null ? supplier.name() : null,
                bill.getPoId(), poNo, bill.getGrnId(), bill.getBillDate(), bill.getDueDate(),
                bill.getStatus().name(), bill.getSubtotal(), bill.getTaxAmount(), bill.getTotalAmount(),
                bill.getPaidAmount(), bill.getJournalEntryId(), bill.getMatchStatus(), bill.getVersion(), lines);
    }

    private Map<String, Object> snapshot(SupplierBill bill) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("billNo", bill.getBillNo());
        snapshot.put("supplierId", bill.getSupplierId());
        snapshot.put("status", bill.getStatus().name());
        snapshot.put("subtotal", bill.getSubtotal().toPlainString());
        snapshot.put("taxAmount", bill.getTaxAmount().toPlainString());
        snapshot.put("totalAmount", bill.getTotalAmount().toPlainString());
        return snapshot;
    }
}
