package com.gnurt.erp.modules.accounting.application;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gnurt.erp.modules.accounting.api.AccountingFacade;
import com.gnurt.erp.modules.accounting.api.dto.AccountingFacadeDtos.JournalEntryCommand;
import com.gnurt.erp.modules.accounting.api.dto.AccountingFacadeDtos.JournalEntryResult;
import com.gnurt.erp.modules.accounting.api.dto.AccountingFacadeDtos.JournalLineCommand;
import com.gnurt.erp.modules.accounting.api.dto.PaymentDtos.AllocationRequest;
import com.gnurt.erp.modules.accounting.api.dto.PaymentDtos.AllocationResponse;
import com.gnurt.erp.modules.accounting.api.dto.PaymentDtos.PaymentResponse;
import com.gnurt.erp.modules.accounting.api.dto.PaymentDtos.SavePaymentRequest;
import com.gnurt.erp.modules.accounting.domain.IdempotencyKey;
import com.gnurt.erp.modules.accounting.domain.JournalSourceType;
import com.gnurt.erp.modules.accounting.domain.Payment;
import com.gnurt.erp.modules.accounting.domain.PaymentAllocation;
import com.gnurt.erp.modules.accounting.domain.PaymentStatus;
import com.gnurt.erp.modules.accounting.domain.PaymentType;
import com.gnurt.erp.modules.accounting.infrastructure.IdempotencyKeyRepository;
import com.gnurt.erp.modules.accounting.infrastructure.PaymentRepository;
import com.gnurt.erp.modules.masterdata.api.MasterDataFacade;
import com.gnurt.erp.modules.purchasing.api.PurchasingFacade;
import com.gnurt.erp.modules.sales.api.SalesFacade;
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
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Unified AR receipts and AP payments with allocation
 * (docs/design/issue-27-payments-allocation-api.md).
 */
@Service
public class PaymentService {

    private static final String ACCOUNT_AR = "1100";
    private static final String ACCOUNT_AP = "2010";

    private final PaymentRepository paymentRepository;
    private final IdempotencyKeyRepository idempotencyRepository;
    private final AccountingFacade accountingFacade;
    private final SalesFacade salesFacade;
    private final PurchasingFacade purchasingFacade;
    private final MasterDataFacade masterDataFacade;
    private final DocumentSequenceService documentSequenceService;
    private final ObjectMapper objectMapper;
    private final ApplicationEventPublisher events;

    public PaymentService(PaymentRepository paymentRepository,
                          IdempotencyKeyRepository idempotencyRepository,
                          AccountingFacade accountingFacade,
                          SalesFacade salesFacade,
                          PurchasingFacade purchasingFacade,
                          MasterDataFacade masterDataFacade,
                          DocumentSequenceService documentSequenceService,
                          ObjectMapper objectMapper,
                          ApplicationEventPublisher events) {
        this.paymentRepository = paymentRepository;
        this.idempotencyRepository = idempotencyRepository;
        this.accountingFacade = accountingFacade;
        this.salesFacade = salesFacade;
        this.purchasingFacade = purchasingFacade;
        this.masterDataFacade = masterDataFacade;
        this.documentSequenceService = documentSequenceService;
        this.objectMapper = objectMapper;
        this.events = events;
    }

    @Transactional(readOnly = true)
    public PageResponse<PaymentResponse> list(String search, PaymentType paymentType, PaymentStatus status,
                                              Pageable pageable) {
        Specification<Payment> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (search != null && !search.isBlank()) {
                predicates.add(cb.like(cb.lower(root.get("paymentNo")),
                        "%" + search.trim().toLowerCase(Locale.ROOT) + "%"));
            }
            if (paymentType != null) {
                predicates.add(cb.equal(root.get("paymentType"), paymentType));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        Page<Payment> page = paymentRepository.findAll(spec, pageable);
        return PageResponse.of(page, this::toResponse);
    }

    @Transactional(readOnly = true)
    public PaymentResponse get(UUID id) {
        return toResponse(findPayment(id));
    }

    /**
     * Creates a DRAFT payment. When an {@code Idempotency-Key} is supplied the stored response is
     * replayed instead of creating a duplicate payment (docs/04-api-conventions.md §2).
     */
    @Transactional
    public PaymentResponse create(SavePaymentRequest request, UUID actorId, String idempotencyKey) {
        String key = idempotencyKey == null || idempotencyKey.isBlank() ? null : idempotencyKey.trim();
        if (key != null) {
            var existing = idempotencyRepository.findById(key);
            if (existing.isPresent() && existing.get().getResponseBody() != null) {
                return objectMapper.convertValue(existing.get().getResponseBody(), PaymentResponse.class);
            }
        }

        validateRequest(request);
        DocumentType documentType = request.paymentType() == PaymentType.RECEIPT
                ? DocumentType.CUSTOMER_RECEIPT : DocumentType.SUPPLIER_PAYMENT;
        Payment payment = new Payment(
                documentSequenceService.nextNumber(documentType),
                request.paymentType(), request.partnerType(), request.partnerId(),
                request.paymentDate(), request.paymentMethod(), request.amount(), request.referenceNote());
        payment.replaceAllocations(buildAllocations(request.allocations()));
        Payment saved = paymentRepository.saveAndFlush(payment);
        PaymentResponse response = toResponse(saved);

        events.publishEvent(AuditLogEvent.of("PAYMENT_CREATE", "PAYMENT", saved.getId(), saved.getPaymentNo(),
                null, snapshot(saved)));

        if (key != null) {
            Map<String, Object> body = objectMapper.convertValue(response,
                    new TypeReference<Map<String, Object>>() {
                    });
            idempotencyRepository.save(new IdempotencyKey(key, actorId, "POST /api/v1/accounting/payments",
                    201, body));
        }
        return response;
    }

    @Transactional
    public PaymentResponse update(UUID id, SavePaymentRequest request) {
        Payment payment = findPayment(id);
        if (!payment.getStatus().canEdit()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Payment can only be edited in DRAFT (status " + payment.getStatus() + ")");
        }
        if (request.version() != null && request.version() != payment.getVersion()) {
            throw new AppException(ErrorCode.OPTIMISTIC_LOCK_CONFLICT,
                    "Payment was modified by another user (expected version " + request.version()
                            + ", current " + payment.getVersion() + ")");
        }
        validateRequest(request);
        payment.update(request.paymentDate(), request.paymentMethod(), request.amount(), request.referenceNote());
        payment.replaceAllocations(List.of());
        paymentRepository.saveAndFlush(payment);
        payment.replaceAllocations(buildAllocations(request.allocations()));
        paymentRepository.saveAndFlush(payment);
        return toResponse(payment);
    }

    /**
     * Posts the payment journal entry and applies every allocation to its invoice / bill:
     * RECEIPT → DR cash / CR 1100 AR; PAYMENT → DR 2010 AP / CR cash.
     */
    @Transactional
    public PaymentResponse post(UUID id) {
        Payment payment = findPayment(id);
        if (!payment.getStatus().canPost()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Cannot post a payment in status " + payment.getStatus());
        }
        payment.validateAllocationTotal();

        for (PaymentAllocation allocation : payment.getAllocations()) {
            if (payment.getPaymentType() == PaymentType.RECEIPT) {
                SalesFacade.InvoiceState invoice = salesFacade.findInvoice(allocation.getTargetId());
                if (!invoice.customerId().equals(payment.getPartnerId())) {
                    throw new AppException(ErrorCode.VALIDATION_ERROR,
                            "Invoice " + invoice.invoiceNo() + " does not belong to this customer");
                }
                BigDecimal outstanding = invoice.totalAmount().subtract(invoice.paidAmount());
                if (allocation.getAllocatedAmount().compareTo(outstanding) > 0) {
                    throw new AppException(ErrorCode.VALIDATION_ERROR,
                            "Allocation " + allocation.getAllocatedAmount().toPlainString()
                                    + " exceeds the outstanding balance " + outstanding.toPlainString()
                                    + " of invoice " + invoice.invoiceNo(),
                            List.of(new AppException.FieldIssue("allocations",
                                    "Exceeds outstanding balance (" + outstanding.toPlainString() + ")")));
                }
                salesFacade.applyInvoicePayment(allocation.getTargetId(), allocation.getAllocatedAmount());
            } else {
                PurchasingFacade.BillState bill = purchasingFacade.findBill(allocation.getTargetId());
                if (!bill.supplierId().equals(payment.getPartnerId())) {
                    throw new AppException(ErrorCode.VALIDATION_ERROR,
                            "Bill " + bill.billNo() + " does not belong to this supplier");
                }
                BigDecimal outstanding = bill.totalAmount().subtract(bill.paidAmount());
                if (allocation.getAllocatedAmount().compareTo(outstanding) > 0) {
                    throw new AppException(ErrorCode.VALIDATION_ERROR,
                            "Allocation " + allocation.getAllocatedAmount().toPlainString()
                                    + " exceeds the outstanding balance " + outstanding.toPlainString()
                                    + " of bill " + bill.billNo(),
                            List.of(new AppException.FieldIssue("allocations",
                                    "Exceeds outstanding balance (" + outstanding.toPlainString() + ")")));
                }
                purchasingFacade.applyBillPayment(allocation.getTargetId(), allocation.getAllocatedAmount());
            }
        }

        String cashAccount = payment.getPaymentMethod().cashAccountCode();
        BigDecimal amount = payment.getAmount();
        List<JournalLineCommand> journalLines = new ArrayList<>();
        JournalSourceType sourceType;
        if (payment.getPaymentType() == PaymentType.RECEIPT) {
            sourceType = JournalSourceType.CUSTOMER_RECEIPT;
            journalLines.add(new JournalLineCommand(cashAccount, "CUSTOMER", payment.getPartnerId(),
                    amount, BigDecimal.ZERO, "Customer receipt " + payment.getPaymentNo()));
            journalLines.add(new JournalLineCommand(ACCOUNT_AR, "CUSTOMER", payment.getPartnerId(),
                    BigDecimal.ZERO, amount, "AR settlement " + payment.getPaymentNo()));
        } else {
            sourceType = JournalSourceType.SUPPLIER_PAYMENT;
            journalLines.add(new JournalLineCommand(ACCOUNT_AP, "SUPPLIER", payment.getPartnerId(),
                    amount, BigDecimal.ZERO, "AP settlement " + payment.getPaymentNo()));
            journalLines.add(new JournalLineCommand(cashAccount, "SUPPLIER", payment.getPartnerId(),
                    BigDecimal.ZERO, amount, "Supplier payment " + payment.getPaymentNo()));
        }

        JournalEntryResult entry = accountingFacade.postEntry(new JournalEntryCommand(
                payment.getPaymentDate(), (payment.getPaymentType() == PaymentType.RECEIPT
                ? "Customer receipt " : "Supplier payment ") + payment.getPaymentNo(),
                sourceType, payment.getId(), payment.getPaymentNo(), journalLines));

        payment.post(entry.entryId());
        paymentRepository.saveAndFlush(payment);
        events.publishEvent(AuditLogEvent.of("PAYMENT_POST", "PAYMENT", payment.getId(), payment.getPaymentNo(),
                null, snapshot(payment)));
        return toResponse(payment);
    }

    @Transactional
    public PaymentResponse cancel(UUID id) {
        Payment payment = findPayment(id);
        payment.cancel();
        paymentRepository.saveAndFlush(payment);
        events.publishEvent(AuditLogEvent.of("PAYMENT_CANCEL", "PAYMENT", payment.getId(), payment.getPaymentNo(),
                null, snapshot(payment)));
        return toResponse(payment);
    }

    // ---------------------------------------------------------------- helpers

    private Payment findPayment(UUID id) {
        return paymentRepository.findWithAllocationsById(id)
                .orElseThrow(() -> new AppException(ErrorCode.RESOURCE_NOT_FOUND, "Payment not found: " + id));
    }

    private void validateRequest(SavePaymentRequest request) {
        if (request.paymentType() == PaymentType.RECEIPT) {
            if (!"CUSTOMER".equals(request.partnerType())) {
                throw new AppException(ErrorCode.VALIDATION_ERROR, "A receipt must have partnerType CUSTOMER",
                        List.of(new AppException.FieldIssue("partnerType", "Must be CUSTOMER for a receipt")));
            }
            if (masterDataFacade.findCustomer(request.partnerId()).isEmpty()) {
                throw new AppException(ErrorCode.RESOURCE_NOT_FOUND, "Customer not found: " + request.partnerId());
            }
        } else {
            if (!"SUPPLIER".equals(request.partnerType())) {
                throw new AppException(ErrorCode.VALIDATION_ERROR, "A payment must have partnerType SUPPLIER",
                        List.of(new AppException.FieldIssue("partnerType", "Must be SUPPLIER for a payment")));
            }
            if (masterDataFacade.findSupplier(request.partnerId()).isEmpty()) {
                throw new AppException(ErrorCode.RESOURCE_NOT_FOUND, "Supplier not found: " + request.partnerId());
            }
        }
        if (request.allocations() != null) {
            for (AllocationRequest allocation : request.allocations()) {
                String expected = request.paymentType() == PaymentType.RECEIPT
                        ? "SALES_INVOICE" : "SUPPLIER_BILL";
                if (!expected.equals(allocation.targetType())) {
                    throw new AppException(ErrorCode.VALIDATION_ERROR,
                            "Allocation targetType must be " + expected + " for a " + request.paymentType(),
                            List.of(new AppException.FieldIssue("allocations.targetType",
                                    "Expected " + expected)));
                }
            }
        }
    }

    private List<PaymentAllocation> buildAllocations(List<AllocationRequest> requests) {
        if (requests == null) {
            return List.of();
        }
        List<PaymentAllocation> allocations = new ArrayList<>();
        for (AllocationRequest request : requests) {
            allocations.add(new PaymentAllocation(request.targetType(), request.targetId(),
                    request.allocatedAmount().setScale(4, RoundingMode.HALF_UP)));
        }
        return allocations;
    }

    private PaymentResponse toResponse(Payment payment) {
        String partnerName = "CUSTOMER".equals(payment.getPartnerType())
                ? masterDataFacade.findCustomer(payment.getPartnerId()).map(c -> c.name()).orElse(null)
                : masterDataFacade.findSupplier(payment.getPartnerId()).map(s -> s.name()).orElse(null);

        List<AllocationResponse> allocations = payment.getAllocations().stream()
                .map(allocation -> new AllocationResponse(allocation.getId(), allocation.getTargetType(),
                        allocation.getTargetId(), allocation.getAllocatedAmount()))
                .toList();

        return new PaymentResponse(payment.getId(), payment.getPaymentNo(), payment.getPaymentType().name(),
                payment.getPartnerType(), payment.getPartnerId(), partnerName, payment.getPaymentDate(),
                payment.getPaymentMethod().name(), payment.getAmount(), payment.getStatus().name(),
                payment.getJournalEntryId(), payment.getReferenceNote(), payment.getVersion(), allocations);
    }

    private Map<String, Object> snapshot(Payment payment) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("paymentNo", payment.getPaymentNo());
        snapshot.put("paymentType", payment.getPaymentType().name());
        snapshot.put("status", payment.getStatus().name());
        snapshot.put("amount", payment.getAmount().toPlainString());
        return snapshot;
    }
}
