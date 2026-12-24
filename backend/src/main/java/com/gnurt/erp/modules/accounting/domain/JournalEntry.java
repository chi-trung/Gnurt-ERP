package com.gnurt.erp.modules.accounting.domain;

import com.gnurt.erp.shared.domain.AuditableEntity;
import com.gnurt.erp.shared.exception.AppException;
import com.gnurt.erp.shared.exception.ErrorCode;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Double-entry journal entry (docs/02-business-flows.md §3, docs/design/issue-10-accounting-journal-engine.md).
 *
 * <p>Hard invariants enforced before posting: at least 2 lines, each line non-negative with
 * exactly one positive side, and {@code SUM(debit) == SUM(credit)} — otherwise
 * {@code UNBALANCED_JOURNAL_ENTRY}. Posted entries are immutable; corrections happen only
 * through {@link #markReversedBy(UUID)} plus a new opposite entry.</p>
 */
@Entity
@Table(name = "journal_entries")
public class JournalEntry extends AuditableEntity {

    @Column(name = "entry_no", nullable = false, unique = true, length = 64)
    private String entryNo;

    @Column(name = "fiscal_period_id")
    private UUID fiscalPeriodId;

    @Column(name = "posting_date", nullable = false)
    private LocalDate postingDate;

    @Column(name = "description", nullable = false)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "source_type", nullable = false, length = 32)
    private JournalSourceType sourceType = JournalSourceType.MANUAL;

    @Column(name = "source_id")
    private UUID sourceId;

    @Column(name = "source_no", length = 64)
    private String sourceNo;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private JournalEntryStatus status = JournalEntryStatus.DRAFT;

    @Column(name = "reversed_by_id")
    private UUID reversedById;

    @Column(name = "posted_by")
    private UUID postedBy;

    @Column(name = "posted_at")
    private Instant postedAt;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    @OneToMany(mappedBy = "entry", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<JournalLine> lines = new ArrayList<>();

    protected JournalEntry() {
        // JPA
    }

    public JournalEntry(String entryNo, LocalDate postingDate, String description,
                        JournalSourceType sourceType, UUID sourceId, String sourceNo) {
        this.entryNo = entryNo;
        this.postingDate = postingDate;
        this.description = description;
        this.sourceType = sourceType == null ? JournalSourceType.MANUAL : sourceType;
        this.sourceId = sourceId;
        this.sourceNo = sourceNo;
        this.status = JournalEntryStatus.DRAFT;
    }

    public String getEntryNo() {
        return entryNo;
    }

    public UUID getFiscalPeriodId() {
        return fiscalPeriodId;
    }

    public LocalDate getPostingDate() {
        return postingDate;
    }

    public String getDescription() {
        return description;
    }

    public JournalSourceType getSourceType() {
        return sourceType;
    }

    public UUID getSourceId() {
        return sourceId;
    }

    public String getSourceNo() {
        return sourceNo;
    }

    public JournalEntryStatus getStatus() {
        return status;
    }

    public UUID getReversedById() {
        return reversedById;
    }

    public UUID getPostedBy() {
        return postedBy;
    }

    public Instant getPostedAt() {
        return postedAt;
    }

    public long getVersion() {
        return version;
    }

    public List<JournalLine> getLines() {
        return lines;
    }

    public void assignFiscalPeriod(UUID fiscalPeriodId) {
        this.fiscalPeriodId = fiscalPeriodId;
    }

    public void update(LocalDate postingDate, String description, JournalSourceType sourceType,
                       UUID sourceId, String sourceNo) {
        if (status == JournalEntryStatus.POSTED) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Posted journal entries are immutable: " + entryNo);
        }
        if (postingDate != null) {
            this.postingDate = postingDate;
        }
        if (description != null) {
            this.description = description;
        }
        if (sourceType != null) {
            this.sourceType = sourceType;
        }
        if (sourceId != null) {
            this.sourceId = sourceId;
        }
        if (sourceNo != null) {
            this.sourceNo = sourceNo;
        }
    }

    public void replaceLines(List<JournalLine> newLines) {
        if (status == JournalEntryStatus.POSTED) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Posted journal entries are immutable: " + entryNo);
        }
        lines.clear();
        newLines.forEach(line -> {
            line.attachTo(this);
            lines.add(line);
        });
    }

    public BigDecimal totalDebit() {
        return lines.stream().map(JournalLine::getDebit).reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(4, RoundingMode.HALF_UP);
    }

    public BigDecimal totalCredit() {
        return lines.stream().map(JournalLine::getCredit).reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(4, RoundingMode.HALF_UP);
    }

    /** Domain guard: >= 2 lines, each single-sided, debits equal credits. */
    public void validateBalance() {
        if (lines.size() < 2) {
            throw new AppException(ErrorCode.UNBALANCED_JOURNAL_ENTRY,
                    "A journal entry needs at least two lines (has " + lines.size() + ")");
        }
        for (JournalLine line : lines) {
            boolean debitOk = line.getDebit().signum() >= 0;
            boolean creditOk = line.getCredit().signum() >= 0;
            boolean oneSide = (line.getDebit().signum() > 0 && line.getCredit().signum() == 0)
                    || (line.getCredit().signum() > 0 && line.getDebit().signum() == 0);
            if (!debitOk || !creditOk || !oneSide) {
                throw new AppException(ErrorCode.UNBALANCED_JOURNAL_ENTRY,
                        "Each journal line must have exactly one positive side (debit or credit)");
            }
        }
        if (totalDebit().compareTo(totalCredit()) != 0) {
            throw new AppException(ErrorCode.UNBALANCED_JOURNAL_ENTRY,
                    "Debits " + totalDebit().toPlainString() + " do not equal credits "
                            + totalCredit().toPlainString());
        }
    }

    public void post(UUID actorId) {
        if (status == JournalEntryStatus.POSTED) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Journal entry is already posted: " + entryNo);
        }
        validateBalance();
        this.status = JournalEntryStatus.POSTED;
        this.postedBy = actorId;
        this.postedAt = Instant.now();
    }

    /** Marks the original entry as reversed by a new compensating entry (never deleted). */
    public void markReversedBy(UUID reversalEntryId) {
        if (status != JournalEntryStatus.POSTED) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Only posted entries can be reversed: " + entryNo);
        }
        if (this.reversedById != null) {
            throw new AppException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Journal entry was already reversed: " + entryNo);
        }
        this.reversedById = reversalEntryId;
    }
}
