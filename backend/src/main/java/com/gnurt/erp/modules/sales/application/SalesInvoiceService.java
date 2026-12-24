package com.gnurt.erp.modules.sales.application;

import com.gnurt.erp.modules.accounting.api.AccountingFacade;
import com.gnurt.erp.modules.accounting.api.dto.AccountingFacadeDtos.JournalEntryCommand;
import com.gnurt.erp.modules.accounting.api.dto.AccountingFacadeDtos.JournalEntryResult;
import com.gnurt.erp.modules.accounting.api.dto.AccountingFacadeDtos.JournalLineCommand;
import com.gnurt.erp.modules.accounting.domain.JournalSourceType;
import com.gnurt.erp.modules.masterdata.api.MasterDataDtosFacade.CustomerInfo;
import com.gnurt.erp.modules.masterdata.api.MasterDataFacade;
import com.gnurt.erp.modules.sales.api.dto.SalesDocsDtos.InvoiceLineRequest;
import com.gnurt.erp.modules.sales.api.dto.SalesDocsDtos.InvoiceLineResponse;
import com.gnurt.erp.modules.sales.api.dto.SalesDocsDtos.SalesInvoiceResponse;
import com.gnurt.erp.modules.sales.api.dto.SalesDocsDtos.SaveInvoiceRequest;
import com.gnurt.erp.modules.sales.domain.SalesInvoice;
import com.gnurt.erp.modules.sales.domain.SalesInvoiceLine;
import com.gnurt.erp.modules.sales.domain.SalesInvoiceStatus;
import com.gnurt.erp.modules.sales.infrastructure.SalesInvoiceRepository;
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
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Sales Invoices: posting creates DR 1100 / CR 4010 + CR 2110
 * (docs/02-business-flows.md §3 posting matrix, docs/design/issue-29-delivery-invoice-return-api.md §3).
 */
@Service
public class SalesInvoiceService {

    private static final String ACCOUNT_AR = "1100";
    private static final String ACCOUNT_REVENUE = "4010";
    private static final String ACCOUNT_OUTPUT_VAT = "2110";

    private final SalesInvoiceRepository invoiceRepository;
    private final SalesOrderRepository orderRepository;
    private final AccountingFacade accountingFacade;
    private final MasterDataFacade masterDataFacade;
    private final DocumentSequenceService documentSequenceService;
    private final ApplicationEventPublisher events;

    public SalesInvoiceService(SalesInvoiceRepository invoiceRepository,
                               SalesOrderRepository orderRepository,
                               AccountingFacade accountingFacade,
                               MasterDataFacade masterDataFacade,
                               DocumentSequenceService documentSequenceService,
                               ApplicationEventPublisher events) {
        this.invoiceRepository = invoiceRepository;
        this.orderRepository = orderRepository;
        this.accountingFacade = accountingFacade;
        this.masterDataFacade = masterDataFacade;
        this.documentSequenceService = documentSequenceService;
        this.events = events;
    }

    @Transactional(readOnly = true)
    public PageResponse<SalesInvoiceResponse> list(String search, SalesInvoiceStatus status, Pageable pageable) {
        Specification<SalesInvoice> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (search != null && !search.isBlank()) {
                predicates.add(cb.like(cb.lower(root.get("invoiceNo")),
                        "%" + search.trim().toLowerCase(Locale.ROOT) + "%"));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        Page<SalesInvoice> page = invoiceRepository.findAll(spec, pageable);
        return PageResponse.of(page, this::toResponse);
    }

    @Transactional(readOnly = true)
    public SalesInvoiceResponse get(UUID id) {
        return toResponse(findInvoice(id));
    }

    @Transactional
    public SalesInvoiceResponse create(SaveInvoiceRequest request) {
        if (masterDataFacade.findCustomer(request.customerId()).isEmpty()) {
            throw new AppException(ErrorCode.RESOURCE_NOT_FOUND, "Customer not found: " + request.customerId());
        }
        if (request.dueDate().isBefore(request.invoiceDate())) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "Due date must be on or after the invoice date",
                    List.of(new AppException.FieldIssue("dueDate", "Due date must be >= invoice date")));
        }
        SalesInvoice invoice = new SalesInvoice(
                documentSequenceService.nextNumber(DocumentType.SALES_INVOICE),
                request.customerId(), request.soId(), request.doId(),
                request.invoiceDate(), request.dueDate());
        invoice.replaceLines(buildLines(request.lines()));
        SalesInvoice saved = invoiceRepository.save(invoice);
        events.publishEvent(AuditLogEvent.of("SALES_INVOICE_CREATE", "SALES_INVOICE", saved.getId(),
                saved.getInvoiceNo(), null, snapshot(saved)));
        return toResponse(saved);
    }

    @Transactional
    public SalesInvoiceResponse update(UUID id, SaveInvoiceRequest request) {
        SalesInvoice invoice = findInvoice(id);
        if (!invoice.getStatus().canEdit()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Sales invoice can only be edited in DRAFT (status " + invoice.getStatus() + ")");
        }
        invoice.update(request.invoiceDate(), request.dueDate());
        invoice.replaceLines(List.of());
        invoiceRepository.saveAndFlush(invoice);
        invoice.replaceLines(buildLines(request.lines()));
        invoiceRepository.saveAndFlush(invoice);
        events.publishEvent(AuditLogEvent.of("SALES_INVOICE_UPDATE", "SALES_INVOICE", invoice.getId(),
                invoice.getInvoiceNo(), null, snapshot(invoice)));
        return toResponse(invoice);
    }

    /** Posts the invoice: DR 1100 AR / CR 4010 Revenue + CR 2110 Output VAT. */
    @Transactional
    public SalesInvoiceResponse post(UUID id) {
        SalesInvoice invoice = findInvoice(id);
        if (!invoice.getStatus().canPost()) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Cannot post a sales invoice in status " + invoice.getStatus());
        }

        List<JournalLineCommand> journalLines = new ArrayList<>();
        if (invoice.getSubtotal().signum() > 0) {
            journalLines.add(new JournalLineCommand(ACCOUNT_REVENUE, "CUSTOMER", invoice.getCustomerId(),
                    BigDecimal.ZERO, invoice.getSubtotal(), "Sales revenue " + invoice.getInvoiceNo()));
        }
        if (invoice.getTaxAmount().signum() > 0) {
            journalLines.add(new JournalLineCommand(ACCOUNT_OUTPUT_VAT, "CUSTOMER", invoice.getCustomerId(),
                    BigDecimal.ZERO, invoice.getTaxAmount(), "Output VAT " + invoice.getInvoiceNo()));
        }
        if (invoice.getTotalAmount().signum() > 0) {
            journalLines.add(new JournalLineCommand(ACCOUNT_AR, "CUSTOMER", invoice.getCustomerId(),
                    invoice.getTotalAmount(), BigDecimal.ZERO, "Accounts receivable " + invoice.getInvoiceNo()));
        }

        UUID journalEntryId = null;
        if (journalLines.size() >= 2) {
            JournalEntryResult result = accountingFacade.postEntry(new JournalEntryCommand(
                    invoice.getInvoiceDate(), "Sales invoice " + invoice.getInvoiceNo(),
                    JournalSourceType.INVOICE, invoice.getId(), invoice.getInvoiceNo(), journalLines));
            journalEntryId = result.entryId();
        }

        invoice.post(journalEntryId);
        invoiceRepository.saveAndFlush(invoice);
        events.publishEvent(AuditLogEvent.of("SALES_INVOICE_POST", "SALES_INVOICE", invoice.getId(),
                invoice.getInvoiceNo(), null, snapshot(invoice)));
        return toResponse(invoice);
    }

    @Transactional
    public SalesInvoiceResponse cancel(UUID id) {
        SalesInvoice invoice = findInvoice(id);
        invoice.cancel();
        invoiceRepository.saveAndFlush(invoice);
        events.publishEvent(AuditLogEvent.of("SALES_INVOICE_CANCEL", "SALES_INVOICE", invoice.getId(),
                invoice.getInvoiceNo(), null, snapshot(invoice)));
        return toResponse(invoice);
    }

    // ---------------------------------------------------------------- helpers

    SalesInvoice findInvoice(UUID id) {
        return invoiceRepository.findWithLinesById(id)
                .orElseThrow(() -> new AppException(ErrorCode.RESOURCE_NOT_FOUND,
                        "Sales invoice not found: " + id));
    }

    private List<SalesInvoiceLine> buildLines(List<InvoiceLineRequest> requests) {
        List<SalesInvoiceLine> lines = new ArrayList<>();
        for (InvoiceLineRequest request : requests) {
            lines.add(new SalesInvoiceLine(request.productId(), request.description().trim(),
                    request.qty(), request.unitPrice(), request.discountRate(), request.taxRate()));
        }
        return lines;
    }

    private SalesInvoiceResponse toResponse(SalesInvoice invoice) {
        CustomerInfo customer = masterDataFacade.findCustomer(invoice.getCustomerId()).orElse(null);
        String soNo = invoice.getSoId() == null ? null
                : orderRepository.findById(invoice.getSoId()).map(o -> o.getSoNo()).orElse(null);

        List<InvoiceLineResponse> lines = invoice.getLines().stream()
                .map(line -> new InvoiceLineResponse(line.getId(), line.getProductId(), line.getDescription(),
                        line.getQty(), line.getUnitPrice(), line.getDiscountRate(), line.getTaxRate(),
                        line.getLineTotal()))
                .toList();

        return new SalesInvoiceResponse(invoice.getId(), invoice.getInvoiceNo(), invoice.getCustomerId(),
                customer != null ? customer.name() : null, invoice.getSoId(), soNo, invoice.getDoId(),
                invoice.getInvoiceDate(), invoice.getDueDate(), invoice.getStatus().name(),
                invoice.getSubtotal(), invoice.getDiscountAmount(), invoice.getTaxAmount(),
                invoice.getTotalAmount(), invoice.getPaidAmount(), invoice.getJournalEntryId(),
                invoice.getVersion(), lines);
    }

    private Map<String, Object> snapshot(SalesInvoice invoice) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("invoiceNo", invoice.getInvoiceNo());
        snapshot.put("status", invoice.getStatus().name());
        snapshot.put("totalAmount", invoice.getTotalAmount().toPlainString());
        return snapshot;
    }
}
