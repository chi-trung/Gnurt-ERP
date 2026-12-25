package com.gnurt.erp.modules.accounting.domain;

import com.gnurt.erp.shared.domain.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "bank_statement_lines")
public class BankStatementLine extends AuditableEntity {

    @Column(name = "statement_id", nullable = false)
    private UUID statementId;

    @Column(name = "tx_date", nullable = false)
    private LocalDate txDate;

    @Column(name = "reference", length = 128)
    private String reference;

    @Column(name = "description", length = 255)
    private String description;

    @Column(name = "amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal amount;

    @Column(name = "match_status", nullable = false, length = 16)
    private String matchStatus = "UNMATCHED";

    @Column(name = "suggested_doc_type", length = 24)
    private String suggestedDocType;

    @Column(name = "suggested_doc_id")
    private UUID suggestedDocId;

    @Column(name = "suggested_doc_no", length = 64)
    private String suggestedDocNo;

    @Column(name = "confidence", precision = 5, scale = 2)
    private BigDecimal confidence;

    @Column(name = "payment_id")
    private UUID paymentId;

    protected BankStatementLine() {
        // JPA
    }

    public BankStatementLine(UUID statementId, LocalDate txDate, String reference, String description,
                             BigDecimal amount) {
        this.statementId = statementId;
        this.txDate = txDate;
        this.reference = reference;
        this.description = description;
        this.amount = amount.setScale(4, RoundingMode.HALF_UP);
        this.matchStatus = "UNMATCHED";
    }

    public UUID getStatementId() {
        return statementId;
    }

    public LocalDate getTxDate() {
        return txDate;
    }

    public String getReference() {
        return reference;
    }

    public String getDescription() {
        return description;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public String getMatchStatus() {
        return matchStatus;
    }

    public String getSuggestedDocType() {
        return suggestedDocType;
    }

    public UUID getSuggestedDocId() {
        return suggestedDocId;
    }

    public String getSuggestedDocNo() {
        return suggestedDocNo;
    }

    public BigDecimal getConfidence() {
        return confidence;
    }

    public UUID getPaymentId() {
        return paymentId;
    }

    public void suggest(String docType, UUID docId, String docNo, BigDecimal confidence) {
        this.matchStatus = "SUGGESTED";
        this.suggestedDocType = docType;
        this.suggestedDocId = docId;
        this.suggestedDocNo = docNo;
        this.confidence = confidence;
    }

    public void reconcile(UUID paymentId) {
        this.matchStatus = "RECONCILED";
        this.paymentId = paymentId;
    }

    public void markIgnored() {
        this.matchStatus = "IGNORED";
    }
}
