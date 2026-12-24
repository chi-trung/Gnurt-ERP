package com.gnurt.erp.modules.accounting.domain;

import com.gnurt.erp.shared.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.UUID;

@Entity
@Table(name = "journal_lines")
public class JournalLine extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "entry_id", nullable = false)
    private JournalEntry entry;

    @Column(name = "account_id", nullable = false)
    private UUID accountId;

    @Column(name = "partner_type", length = 16)
    private String partnerType;

    @Column(name = "partner_id")
    private UUID partnerId;

    @Column(name = "debit", nullable = false, precision = 19, scale = 4)
    private BigDecimal debit = BigDecimal.ZERO;

    @Column(name = "credit", nullable = false, precision = 19, scale = 4)
    private BigDecimal credit = BigDecimal.ZERO;

    @Column(name = "line_note")
    private String lineNote;

    protected JournalLine() {
        // JPA
    }

    public JournalLine(UUID accountId, BigDecimal debit, BigDecimal credit, String partnerType,
                       UUID partnerId, String lineNote) {
        this.accountId = accountId;
        this.debit = scale(debit);
        this.credit = scale(credit);
        this.partnerType = partnerType;
        this.partnerId = partnerId;
        this.lineNote = lineNote;
    }

    void attachTo(JournalEntry entry) {
        this.entry = entry;
    }

    public JournalEntry getEntry() {
        return entry;
    }

    public UUID getAccountId() {
        return accountId;
    }

    public String getPartnerType() {
        return partnerType;
    }

    public UUID getPartnerId() {
        return partnerId;
    }

    public BigDecimal getDebit() {
        return debit;
    }

    public BigDecimal getCredit() {
        return credit;
    }

    public String getLineNote() {
        return lineNote;
    }

    private static BigDecimal scale(BigDecimal value) {
        return (value == null ? BigDecimal.ZERO : value).setScale(4, RoundingMode.HALF_UP);
    }
}
