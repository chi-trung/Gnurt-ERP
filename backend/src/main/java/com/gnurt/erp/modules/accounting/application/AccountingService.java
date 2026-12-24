package com.gnurt.erp.modules.accounting.application;

import com.gnurt.erp.modules.accounting.api.AccountingFacade;
import com.gnurt.erp.modules.accounting.api.dto.AccountingDtos.CreateJournalEntryRequest;
import com.gnurt.erp.modules.accounting.api.dto.AccountingDtos.JournalEntryResponse;
import com.gnurt.erp.modules.accounting.api.dto.AccountingDtos.JournalLineRequest;
import com.gnurt.erp.modules.accounting.api.dto.AccountingDtos.JournalLineResponse;
import com.gnurt.erp.modules.accounting.api.dto.AccountingDtos.TrialBalanceRowResponse;
import com.gnurt.erp.modules.accounting.api.dto.AccountingFacadeDtos.JournalEntryCommand;
import com.gnurt.erp.modules.accounting.api.dto.AccountingFacadeDtos.JournalEntryResult;
import com.gnurt.erp.modules.accounting.api.dto.AccountingFacadeDtos.JournalLineCommand;
import com.gnurt.erp.modules.accounting.domain.FiscalPeriod;
import com.gnurt.erp.modules.accounting.domain.JournalEntry;
import com.gnurt.erp.modules.accounting.domain.JournalEntryStatus;
import com.gnurt.erp.modules.accounting.domain.JournalLine;
import com.gnurt.erp.modules.accounting.domain.JournalSourceType;
import com.gnurt.erp.modules.accounting.infrastructure.FiscalPeriodRepository;
import com.gnurt.erp.modules.accounting.infrastructure.JournalEntryRepository;
import com.gnurt.erp.modules.accounting.infrastructure.JournalLineRepository;
import com.gnurt.erp.modules.masterdata.api.MasterDataDtosFacade.AccountInfo;
import com.gnurt.erp.modules.masterdata.api.MasterDataFacade;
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
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Double-entry journal engine (docs/02-business-flows.md §2.8 & §3,
 * docs/design/issue-10-accounting-journal-engine.md).
 */
@Service
public class AccountingService implements AccountingFacade {

    private final JournalEntryRepository entryRepository;
    private final JournalLineRepository lineRepository;
    private final FiscalPeriodRepository periodRepository;
    private final MasterDataFacade masterDataFacade;
    private final DocumentSequenceService documentSequenceService;
    private final ApplicationEventPublisher events;

    public AccountingService(JournalEntryRepository entryRepository,
                             JournalLineRepository lineRepository,
                             FiscalPeriodRepository periodRepository,
                             MasterDataFacade masterDataFacade,
                             DocumentSequenceService documentSequenceService,
                             ApplicationEventPublisher events) {
        this.entryRepository = entryRepository;
        this.lineRepository = lineRepository;
        this.periodRepository = periodRepository;
        this.masterDataFacade = masterDataFacade;
        this.documentSequenceService = documentSequenceService;
        this.events = events;
    }

    // ---------------------------------------------------------------- AccountingFacade

    @Override
    @Transactional
    public JournalEntryResult postEntry(JournalEntryCommand command) {
        if (command.postingDate() == null) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "Posting date is required");
        }
        Map<String, UUID> accountIds = resolveAccountCodes(command.lines().stream()
                .map(JournalLineCommand::accountCode).toList());

        JournalEntry entry = new JournalEntry(
                documentSequenceService.nextNumber(DocumentType.JOURNAL_ENTRY),
                command.postingDate(),
                command.description() == null || command.description().isBlank()
                        ? "Automated posting" : command.description(),
                command.sourceType() == null ? JournalSourceType.MANUAL : command.sourceType(),
                command.sourceId(), command.sourceNo());

        List<JournalLine> lines = new ArrayList<>();
        for (JournalLineCommand line : command.lines()) {
            UUID accountId = accountIds.get(line.accountCode());
            if (accountId == null) {
                throw new AppException(ErrorCode.VALIDATION_ERROR, "Unknown account code: " + line.accountCode());
            }
            lines.add(new JournalLine(accountId, line.debit(), line.credit(), line.partnerType(),
                    line.partnerId(), line.lineNote()));
        }
        entry.replaceLines(lines);
        entry.validateBalance();

        FiscalPeriod period = resolveOpenPeriod(command.postingDate());
        entry.assignFiscalPeriod(period.getId());
        entry.post(currentActorId());
        JournalEntry saved = entryRepository.saveAndFlush(entry);
        events.publishEvent(AuditLogEvent.of("JOURNAL_ENTRY_POST", "JOURNAL_ENTRY", saved.getId(),
                saved.getEntryNo(), null, snapshot(saved)));
        return new JournalEntryResult(saved.getId(), saved.getEntryNo(), saved.getPostingDate(),
                saved.totalDebit(), saved.totalCredit());
    }

    // ---------------------------------------------------------------- manual journal entries

    @Transactional(readOnly = true)
    public PageResponse<JournalEntryResponse> list(String search, JournalEntryStatus status,
                                                   LocalDate fromDate, LocalDate toDate, Pageable pageable) {
        Specification<JournalEntry> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (search != null && !search.isBlank()) {
                String pattern = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("entryNo")), pattern),
                        cb.like(cb.lower(root.get("description")), pattern)));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (fromDate != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("postingDate"), fromDate));
            }
            if (toDate != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("postingDate"), toDate));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        Page<JournalEntry> page = entryRepository.findAll(spec, pageable);
        return PageResponse.of(page, this::toResponse);
    }

    @Transactional(readOnly = true)
    public JournalEntryResponse get(UUID id) {
        return toResponse(findEntry(id));
    }

    @Transactional
    public JournalEntryResponse createManual(CreateJournalEntryRequest request) {
        JournalEntry entry = new JournalEntry(
                documentSequenceService.nextNumber(DocumentType.JOURNAL_ENTRY),
                request.postingDate(), request.description().trim(),
                request.sourceType() == null ? JournalSourceType.MANUAL : request.sourceType(),
                request.sourceId(), request.sourceNo());
        entry.replaceLines(buildLines(request.lines()));
        entry.validateBalance();
        JournalEntry saved = entryRepository.saveAndFlush(entry);
        events.publishEvent(AuditLogEvent.of("JOURNAL_ENTRY_CREATE", "JOURNAL_ENTRY", saved.getId(),
                saved.getEntryNo(), null, snapshot(saved)));
        return toResponse(saved);
    }

    @Transactional
    public JournalEntryResponse update(UUID id, CreateJournalEntryRequest request) {
        JournalEntry entry = findEntry(id);
        if (entry.getStatus() == JournalEntryStatus.POSTED) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Posted journal entries are immutable: " + entry.getEntryNo());
        }
        entry.update(request.postingDate(), request.description().trim(), request.sourceType(),
                request.sourceId(), request.sourceNo());
        entry.replaceLines(buildLines(request.lines()));
        entry.validateBalance();
        entryRepository.saveAndFlush(entry);
        return toResponse(entry);
    }

    @Transactional
    public JournalEntryResponse post(UUID id) {
        JournalEntry entry = findEntry(id);
        FiscalPeriod period = resolveOpenPeriod(entry.getPostingDate());
        entry.assignFiscalPeriod(period.getId());
        entry.post(currentActorId());
        entryRepository.saveAndFlush(entry);
        events.publishEvent(AuditLogEvent.of("JOURNAL_ENTRY_POST", "JOURNAL_ENTRY", entry.getId(),
                entry.getEntryNo(), null, snapshot(entry)));
        return toResponse(entry);
    }

    /**
     * Creates a NEW opposite POSTED entry swapping every debit/credit and marks the original
     * with {@code reversed_by_id}; the original is never deleted or mutated otherwise.
     */
    @Transactional
    public JournalEntryResponse reverse(UUID id, String reason) {
        if (reason == null || reason.isBlank()) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "A reversal reason is required",
                    List.of(new AppException.FieldIssue("reason", "Reason must not be blank")));
        }
        JournalEntry original = findEntry(id);
        if (original.getStatus() != JournalEntryStatus.POSTED) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Only posted journal entries can be reversed: " + original.getEntryNo());
        }
        if (original.getReversedById() != null) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Journal entry was already reversed: " + original.getEntryNo());
        }

        JournalEntry reversal = new JournalEntry(
                documentSequenceService.nextNumber(DocumentType.JOURNAL_ENTRY),
                original.getPostingDate(),
                "Reversal of " + original.getEntryNo() + ": " + reason.trim(),
                original.getSourceType(), original.getSourceId(), original.getSourceNo());
        List<JournalLine> reversalLines = new ArrayList<>();
        for (JournalLine line : original.getLines()) {
            reversalLines.add(new JournalLine(line.getAccountId(), line.getCredit(), line.getDebit(),
                    line.getPartnerType(), line.getPartnerId(), "Reversal"));
        }
        reversal.replaceLines(reversalLines);
        reversal.validateBalance();

        FiscalPeriod period = resolveOpenPeriod(reversal.getPostingDate());
        reversal.assignFiscalPeriod(period.getId());
        UUID actorId = currentActorId();
        reversal.post(actorId);
        JournalEntry savedReversal = entryRepository.saveAndFlush(reversal);

        original.markReversedBy(savedReversal.getId());
        entryRepository.saveAndFlush(original);

        events.publishEvent(AuditLogEvent.of("JOURNAL_ENTRY_REVERSE", "JOURNAL_ENTRY", original.getId(),
                original.getEntryNo(), snapshot(original), snapshot(savedReversal)));
        return toResponse(savedReversal);
    }

    // ---------------------------------------------------------------- reports

    @Transactional(readOnly = true)
    public List<TrialBalanceRowResponse> trialBalance() {
        List<Object[]> sums = lineRepository.trialBalanceSums();
        Set<UUID> accountIds = new HashSet<>();
        sums.forEach(row -> accountIds.add((UUID) row[0]));
        Map<UUID, AccountInfo> accounts = masterDataFacade.findAccounts(accountIds);

        return sums.stream()
                .map(row -> {
                    UUID accountId = (UUID) row[0];
                    AccountInfo account = accounts.get(accountId);
                    BigDecimal debit = (BigDecimal) row[1];
                    BigDecimal credit = (BigDecimal) row[2];
                    return new TrialBalanceRowResponse(accountId,
                            account != null ? account.code() : null,
                            account != null ? account.name() : null,
                            account != null ? account.accountType() : null,
                            debit == null ? BigDecimal.ZERO : debit.setScale(4, RoundingMode.HALF_UP),
                            credit == null ? BigDecimal.ZERO : credit.setScale(4, RoundingMode.HALF_UP));
                })
                .sorted(Comparator.comparing(row -> row.accountCode() == null ? "" : row.accountCode()))
                .toList();
    }

    // ---------------------------------------------------------------- helpers

    JournalEntry findEntry(UUID id) {
        return entryRepository.findWithLinesById(id)
                .orElseThrow(() -> new AppException(ErrorCode.RESOURCE_NOT_FOUND, "Journal entry not found: " + id));
    }

    /**
     * Finds the fiscal period covering the date; auto-creates the monthly OPEN period when
     * missing; throws FISCAL_PERIOD_CLOSED when it is closed.
     */
    FiscalPeriod resolveOpenPeriod(LocalDate postingDate) {
        List<FiscalPeriod> covering = periodRepository.findCovering(postingDate);
        if (!covering.isEmpty()) {
            FiscalPeriod period = covering.get(0);
            if (period.isClosed()) {
                throw new AppException(ErrorCode.FISCAL_PERIOD_CLOSED,
                        "Posting date " + postingDate + " falls inside the closed fiscal period " + period.getCode());
            }
            return period;
        }
        YearMonth month = YearMonth.from(postingDate);
        String code = month.toString();
        FiscalPeriod period = new FiscalPeriod(code, month.atDay(1), month.atEndOfMonth());
        return periodRepository.save(period);
    }

    private Map<String, UUID> resolveAccountCodes(List<String> codes) {
        Set<String> wanted = new HashSet<>();
        codes.forEach(code -> wanted.add(code));
        Map<String, UUID> resolved = masterDataFacade.findAccountIdsByCodes(wanted);
        List<String> missing = wanted.stream().filter(code -> !resolved.containsKey(code)).toList();
        if (!missing.isEmpty()) {
            throw new AppException(ErrorCode.VALIDATION_ERROR,
                    "Unknown account code(s): " + String.join(", ", missing));
        }
        return resolved;
    }

    private List<JournalLine> buildLines(List<JournalLineRequest> requests) {
        List<JournalLine> lines = new ArrayList<>();
        for (JournalLineRequest request : requests) {
            lines.add(new JournalLine(request.accountId(), request.debit(), request.credit(),
                    request.partnerType(), request.partnerId(), request.lineNote()));
        }
        return lines;
    }

    private JournalEntryResponse toResponse(JournalEntry entry) {
        Set<UUID> accountIds = new HashSet<>();
        entry.getLines().forEach(line -> accountIds.add(line.getAccountId()));
        Map<UUID, AccountInfo> accounts = masterDataFacade.findAccounts(accountIds);

        List<JournalLineResponse> lines = entry.getLines().stream()
                .map(line -> {
                    AccountInfo account = accounts.get(line.getAccountId());
                    return new JournalLineResponse(line.getId(), line.getAccountId(),
                            account != null ? account.code() : null,
                            account != null ? account.name() : null,
                            line.getPartnerType(), line.getPartnerId(),
                            line.getDebit(), line.getCredit(), line.getLineNote());
                })
                .toList();

        return new JournalEntryResponse(entry.getId(), entry.getEntryNo(), entry.getPostingDate(),
                entry.getDescription(), entry.getSourceType().name(), entry.getSourceId(), entry.getSourceNo(),
                entry.totalDebit(), entry.totalCredit(), entry.getStatus().name(), entry.getReversedById(),
                entry.getPostedAt(), entry.getVersion(), lines);
    }

    private Map<String, Object> snapshot(JournalEntry entry) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("entryNo", entry.getEntryNo());
        snapshot.put("postingDate", entry.getPostingDate() == null ? null : entry.getPostingDate().toString());
        snapshot.put("description", entry.getDescription());
        snapshot.put("sourceType", entry.getSourceType().name());
        snapshot.put("status", entry.getStatus().name());
        snapshot.put("totalDebit", entry.totalDebit().toPlainString());
        snapshot.put("totalCredit", entry.totalCredit().toPlainString());
        return snapshot;
    }

    private UUID currentActorId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            return null;
        }
        try {
            return UUID.fromString(authentication.getName());
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }
}
