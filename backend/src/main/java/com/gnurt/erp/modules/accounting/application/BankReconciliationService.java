package com.gnurt.erp.modules.accounting.application;

import com.gnurt.erp.modules.accounting.api.dto.BankReconciliationDtos.BankStatementDto;
import com.gnurt.erp.modules.accounting.api.dto.BankReconciliationDtos.BankStatementLineDto;
import com.gnurt.erp.modules.accounting.api.dto.BankReconciliationDtos.ReconcileBankLinesRequest;
import com.gnurt.erp.modules.accounting.api.dto.BankReconciliationDtos.ReconcileBankLinesResult;
import com.gnurt.erp.modules.accounting.api.dto.BankReconciliationDtos.ReconcileLineOverride;
import com.gnurt.erp.modules.accounting.api.dto.PaymentDtos.AllocationRequest;
import com.gnurt.erp.modules.accounting.api.dto.PaymentDtos.PaymentResponse;
import com.gnurt.erp.modules.accounting.api.dto.PaymentDtos.SavePaymentRequest;
import com.gnurt.erp.modules.accounting.domain.BankStatement;
import com.gnurt.erp.modules.accounting.domain.BankStatementLine;
import com.gnurt.erp.modules.accounting.domain.PaymentMethod;
import com.gnurt.erp.modules.accounting.domain.PaymentType;
import com.gnurt.erp.modules.accounting.infrastructure.BankStatementLineRepository;
import com.gnurt.erp.modules.accounting.infrastructure.BankStatementRepository;
import com.gnurt.erp.shared.audit.AuditLogEvent;
import com.gnurt.erp.shared.exception.AppException;
import com.gnurt.erp.shared.exception.ErrorCode;
import com.gnurt.erp.shared.sequence.DocumentSequenceService;
import com.gnurt.erp.shared.sequence.DocumentType;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Bank statement CSV import and auto-reconciliation against open AR invoices and AP bills
 * (issue #106, docs/design/issue-106-bank-reconciliation.md).
 */
@Service
public class BankReconciliationService {

    private static final DateTimeFormatter DMY = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final BankStatementRepository statementRepository;
    private final BankStatementLineRepository lineRepository;
    private final PaymentService paymentService;
    private final DocumentSequenceService documentSequenceService;
    private final JdbcTemplate jdbcTemplate;
    private final ApplicationEventPublisher events;

    public BankReconciliationService(BankStatementRepository statementRepository,
                                     BankStatementLineRepository lineRepository,
                                     PaymentService paymentService,
                                     DocumentSequenceService documentSequenceService,
                                     JdbcTemplate jdbcTemplate,
                                     ApplicationEventPublisher events) {
        this.statementRepository = statementRepository;
        this.lineRepository = lineRepository;
        this.paymentService = paymentService;
        this.documentSequenceService = documentSequenceService;
        this.jdbcTemplate = jdbcTemplate;
        this.events = events;
    }

    @Transactional(readOnly = true)
    public List<BankStatementDto> listStatements() {
        return statementRepository.findAllByOrderByImportedAtDesc().stream()
                .map(this::toDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<BankStatementLineDto> listLines(UUID statementId) {
        if (!statementRepository.existsById(statementId)) {
            throw new AppException(ErrorCode.RESOURCE_NOT_FOUND, "Bank statement not found: " + statementId);
        }
        return lineRepository.findByStatementIdOrderByTxDateAscIdAsc(statementId).stream()
                .map(this::toLineDto)
                .toList();
    }

    @Transactional
    public BankStatementDto importCsv(MultipartFile file, String accountCode) {
        if (file == null || file.isEmpty()) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "A CSV file is required",
                    List.of(new AppException.FieldIssue("file", "A non-empty CSV file is required")));
        }
        String content;
        try {
            content = new String(file.getBytes(), StandardCharsets.UTF_8);
        } catch (IOException ex) {
            throw new AppException(ErrorCode.INTERNAL_ERROR, "Unable to read the uploaded CSV file");
        }
        if (content.startsWith("\uFEFF")) {
            content = content.substring(1);
        }

        List<ParsedRow> rows = new ArrayList<>();
        List<AppException.FieldIssue> issues = new ArrayList<>();
        String[] lines = content.split("\\r?\\n");
        int lineNo = 0;
        for (String raw : lines) {
            lineNo++;
            if (raw == null || raw.isBlank()) {
                continue;
            }
            List<String> cells = splitCsvLine(raw);
            if (cells.isEmpty()) {
                continue;
            }
            LocalDate date = tryParseDate(cells.get(0));
            if (date == null) {
                // header row or malformed first row; only skip as header on the first non-empty line
                if (rows.isEmpty() && issues.isEmpty()) {
                    continue;
                }
                issues.add(new AppException.FieldIssue("row " + lineNo,
                        "Invalid transaction_date '" + cells.get(0) + "'"));
                continue;
            }
            if (cells.size() < 4) {
                issues.add(new AppException.FieldIssue("row " + lineNo,
                        "Expected 4 columns: transaction_date,reference,description,amount"));
                continue;
            }
            BigDecimal amount;
            try {
                amount = new BigDecimal(cells.get(3).trim().replace(",", ""));
            } catch (NumberFormatException ex) {
                issues.add(new AppException.FieldIssue("row " + lineNo, "Invalid amount '" + cells.get(3) + "'"));
                continue;
            }
            if (amount.signum() == 0) {
                issues.add(new AppException.FieldIssue("row " + lineNo, "Amount must not be zero"));
                continue;
            }
            rows.add(new ParsedRow(date, trimToNull(cells.get(1)), trimToNull(cells.get(2)), amount));
        }
        if (!issues.isEmpty()) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "CSV contains invalid rows", issues);
        }
        if (rows.isEmpty()) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "The CSV file contains no transaction rows",
                    List.of(new AppException.FieldIssue("file", "No data rows found")));
        }

        BankStatement statement = new BankStatement(
                documentSequenceService.nextNumber(DocumentType.BANK_STATEMENT),
                accountCode, file.getOriginalFilename() == null ? "statement.csv" : file.getOriginalFilename());
        BankStatement saved = statementRepository.saveAndFlush(statement);

        List<OpenDoc> openInvoices = openInvoices();
        List<OpenDoc> openBills = openBills();
        int matched = 0;
        for (ParsedRow row : rows) {
            BankStatementLine line = new BankStatementLine(saved.getId(), row.date(), row.reference(),
                    row.description(), row.amount());
            matchLine(line, openInvoices, openBills);
            if (!"UNMATCHED".equals(line.getMatchStatus())) {
                matched++;
            }
            lineRepository.save(line);
        }
        lineRepository.flush();
        saved.updateCounts(rows.size(), matched);
        statementRepository.saveAndFlush(saved);
        events.publishEvent(AuditLogEvent.of("BANK_STATEMENT_IMPORT", "BANK_STATEMENT", saved.getId(),
                saved.getStatementNo(), null, Map.of("totalLines", String.valueOf(rows.size()),
                        "matchedLines", String.valueOf(matched))));
        return toDto(saved);
    }

    @Transactional
    public ReconcileBankLinesResult reconcile(ReconcileBankLinesRequest request, UUID actorId) {
        Map<UUID, ReconcileLineOverride> overrides = new HashMap<>();
        if (request.overrides() != null) {
            for (ReconcileLineOverride override : request.overrides()) {
                if (override.lineId() != null) {
                    overrides.put(override.lineId(), override);
                }
            }
        }
        List<UUID> paymentIds = new ArrayList<>();
        List<BankStatementLineDto> resultLines = new ArrayList<>();
        Set<UUID> touchedStatements = new HashSet<>();
        int reconciled = 0;
        for (UUID lineId : request.lineIds()) {
            BankStatementLine line = lineRepository.findById(lineId)
                    .orElseThrow(() -> new AppException(ErrorCode.RESOURCE_NOT_FOUND,
                            "Bank statement line not found: " + lineId));
            if ("RECONCILED".equals(line.getMatchStatus())) {
                continue;
            }
            ReconcileLineOverride override = overrides.get(lineId);
            String docType = override != null && override.docType() != null
                    ? override.docType().trim().toUpperCase(Locale.ROOT) : line.getSuggestedDocType();
            UUID docId = override != null && override.docId() != null ? override.docId() : line.getSuggestedDocId();
            if (docType == null || docId == null) {
                throw new AppException(ErrorCode.VALIDATION_ERROR,
                        "Statement line " + lineId + " has no suggested document to reconcile",
                        List.of(new AppException.FieldIssue("lineIds",
                                "No suggested document for line " + lineId + "; provide an override")));
            }
            BigDecimal amount = line.getAmount().abs();
            PaymentResponse payment;
            if ("SALES_INVOICE".equals(docType)) {
                InvoiceRow invoice = findInvoice(docId);
                payment = createAndPostPayment(PaymentType.RECEIPT, "CUSTOMER", invoice.customerId(),
                        "SALES_INVOICE", docId, amount, line, actorId);
            } else if ("SUPPLIER_BILL".equals(docType)) {
                BillRow bill = findBill(docId);
                payment = createAndPostPayment(PaymentType.PAYMENT, "SUPPLIER", bill.supplierId(),
                        "SUPPLIER_BILL", docId, amount, line, actorId);
            } else {
                throw new AppException(ErrorCode.VALIDATION_ERROR, "Unsupported docType " + docType,
                        List.of(new AppException.FieldIssue("overrides", "docType must be SALES_INVOICE or SUPPLIER_BILL")));
            }
            line.reconcile(payment.id());
            lineRepository.save(line);
            paymentIds.add(payment.id());
            resultLines.add(toLineDto(line));
            touchedStatements.add(line.getStatementId());
            reconciled++;
        }
        lineRepository.flush();
        for (UUID statementId : touchedStatements) {
            refreshStatementCounts(statementId);
        }
        return new ReconcileBankLinesResult(reconciled, paymentIds, resultLines);
    }

    // ---------------------------------------------------------------- matching + payment

    private void matchLine(BankStatementLine line, List<OpenDoc> openInvoices, List<OpenDoc> openBills) {
        boolean inflow = line.getAmount().signum() > 0;
        String docType = inflow ? "SALES_INVOICE" : "SUPPLIER_BILL";
        List<OpenDoc> docs = inflow ? openInvoices : openBills;
        BigDecimal target = line.getAmount().abs();
        String haystack = ((line.getReference() == null ? "" : line.getReference()) + " "
                + (line.getDescription() == null ? "" : line.getDescription())).toLowerCase(Locale.ROOT);

        for (OpenDoc doc : docs) {
            if (doc.docNo() != null
                    && haystack.contains(doc.docNo().toLowerCase(Locale.ROOT))
                    && doc.outstanding().compareTo(target) == 0) {
                line.suggest(docType, doc.id(), doc.docNo(), new BigDecimal("1.00"));
                return;
            }
        }
        List<OpenDoc> exactAmount = docs.stream()
                .filter(doc -> doc.outstanding().compareTo(target) == 0)
                .toList();
        if (exactAmount.size() == 1) {
            OpenDoc doc = exactAmount.get(0);
            line.suggest(docType, doc.id(), doc.docNo(), new BigDecimal("0.75"));
        }
    }

    private PaymentResponse createAndPostPayment(PaymentType paymentType, String partnerType, UUID partnerId,
                                                 String targetType, UUID targetId, BigDecimal amount,
                                                 BankStatementLine line, UUID actorId) {
        if (amount.compareTo(outstandingOf(targetType, targetId)) > 0) {
            throw new AppException(ErrorCode.VALIDATION_ERROR,
                    "Bank line amount " + amount + " exceeds the outstanding balance of the matched document",
                    List.of(new AppException.FieldIssue("lineIds", "Amount exceeds outstanding balance")));
        }
        String note = "Bank reconciliation " + line.getReference();
        SavePaymentRequest request = new SavePaymentRequest(paymentType, partnerType, partnerId,
                line.getTxDate(), PaymentMethod.BANK_TRANSFER, amount, note,
                List.of(new AllocationRequest(targetType, targetId, amount)), null);
        PaymentResponse created = paymentService.create(request, actorId, "bank-recon-" + line.getId());
        if ("DRAFT".equals(created.status())) {
            return paymentService.post(created.id());
        }
        return created;
    }

    private BigDecimal outstandingOf(String targetType, UUID targetId) {
        String table = "SALES_INVOICE".equals(targetType) ? "sales_invoices" : "supplier_bills";
        BigDecimal value = jdbcTemplate.queryForObject(
                "select coalesce(total_amount - paid_amount, 0) from " + table + " where id = ?",
                BigDecimal.class, targetId);
        return value == null ? BigDecimal.ZERO : value;
    }

    private record InvoiceRow(UUID customerId) {
    }

    private InvoiceRow findInvoice(UUID id) {
        List<InvoiceRow> rows = jdbcTemplate.query("""
                select customer_id, status from sales_invoices where id = ?
                """, (rs, rowNum) -> {
            String status = rs.getString("status");
            if (!"POSTED".equals(status) && !"PARTIALLY_PAID".equals(status)) {
                throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                        "Invoice is not open for reconciliation (status " + status + ")");
            }
            return new InvoiceRow(rs.getObject("customer_id", UUID.class));
        }, id);
        if (rows.isEmpty()) {
            throw new AppException(ErrorCode.RESOURCE_NOT_FOUND, "Sales invoice not found: " + id);
        }
        return rows.get(0);
    }

    private record BillRow(UUID supplierId) {
    }

    private BillRow findBill(UUID id) {
        List<BillRow> rows = jdbcTemplate.query("""
                select supplier_id, status from supplier_bills where id = ?
                """, (rs, rowNum) -> {
            String status = rs.getString("status");
            if (!"POSTED".equals(status) && !"PARTIALLY_PAID".equals(status)) {
                throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                        "Supplier bill is not open for reconciliation (status " + status + ")");
            }
            return new BillRow(rs.getObject("supplier_id", UUID.class));
        }, id);
        if (rows.isEmpty()) {
            throw new AppException(ErrorCode.RESOURCE_NOT_FOUND, "Supplier bill not found: " + id);
        }
        return rows.get(0);
    }

    private List<OpenDoc> openInvoices() {
        return jdbcTemplate.query("""
                select id, invoice_no as doc_no, (total_amount - paid_amount) as outstanding
                from sales_invoices
                where status in ('POSTED', 'PARTIALLY_PAID') and total_amount > paid_amount
                """, (rs, rowNum) -> new OpenDoc(
                rs.getObject("id", UUID.class),
                rs.getString("doc_no"),
                scale(rs.getBigDecimal("outstanding"))));
    }

    private List<OpenDoc> openBills() {
        return jdbcTemplate.query("""
                select id, bill_no as doc_no, (total_amount - paid_amount) as outstanding
                from supplier_bills
                where status in ('POSTED', 'PARTIALLY_PAID') and total_amount > paid_amount
                """, (rs, rowNum) -> new OpenDoc(
                rs.getObject("id", UUID.class),
                rs.getString("doc_no"),
                scale(rs.getBigDecimal("outstanding"))));
    }

    private void refreshStatementCounts(UUID statementId) {
        statementRepository.findById(statementId).ifPresent(statement -> {
            int matched = (int) lineRepository.countByStatementIdAndMatchStatusIn(statementId,
                    List.of("SUGGESTED", "RECONCILED"));
            statement.updateCounts(statement.getTotalLines(), matched);
            statementRepository.saveAndFlush(statement);
        });
    }

    // ---------------------------------------------------------------- csv parsing

    private List<String> splitCsvLine(String raw) {
        List<String> cells = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c == '"') {
                if (inQuotes && i + 1 < raw.length() && raw.charAt(i + 1) == '"') {
                    current.append('"');
                    i++;
                } else {
                    inQuotes = !inQuotes;
                }
            } else if (c == ',' && !inQuotes) {
                cells.add(current.toString());
                current.setLength(0);
            } else {
                current.append(c);
            }
        }
        cells.add(current.toString());
        return cells;
    }

    private LocalDate tryParseDate(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String value = raw.trim();
        try {
            return LocalDate.parse(value);
        } catch (DateTimeParseException ignored) {
            // try dd/MM/yyyy
        }
        try {
            return LocalDate.parse(value, DMY);
        } catch (DateTimeParseException ignored) {
            return null;
        }
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private BigDecimal scale(BigDecimal value) {
        return (value == null ? BigDecimal.ZERO : value).setScale(4, RoundingMode.HALF_UP);
    }

    // ---------------------------------------------------------------- mapping

    private BankStatementDto toDto(BankStatement statement) {
        return new BankStatementDto(statement.getId(), statement.getStatementNo(), statement.getAccountCode(),
                statement.getFileName(), statement.getImportedAt(), statement.getTotalLines(),
                statement.getMatchedLines());
    }

    private BankStatementLineDto toLineDto(BankStatementLine line) {
        return new BankStatementLineDto(line.getId(), line.getStatementId(), line.getTxDate(),
                line.getReference(), line.getDescription(), line.getAmount(), line.getMatchStatus(),
                line.getSuggestedDocType(), line.getSuggestedDocId(), line.getSuggestedDocNo(),
                line.getConfidence(), line.getPaymentId());
    }

    private record ParsedRow(LocalDate date, String reference, String description, BigDecimal amount) {
    }

    private record OpenDoc(UUID id, String docNo, BigDecimal outstanding) {
    }
}
