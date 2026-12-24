package com.gnurt.erp.shared.sequence;

import com.gnurt.erp.shared.domain.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/**
 * Atomic counter backing document numbers such as PO-2026-00001.
 * Never derived from MAX(id) + 1 (AGENTS.md §3).
 */
@Entity
@Table(name = "document_sequences")
public class DocumentSequence extends AuditableEntity {

    @Column(name = "doc_type", nullable = false, length = 32)
    private String docType;

    @Column(name = "prefix", nullable = false, length = 16)
    private String prefix;

    @Column(name = "fiscal_year", nullable = false)
    private int fiscalYear;

    @Column(name = "next_value", nullable = false)
    private long nextValue;

    protected DocumentSequence() {
        // JPA
    }

    public DocumentSequence(String docType, String prefix, int fiscalYear) {
        this.docType = docType;
        this.prefix = prefix;
        this.fiscalYear = fiscalYear;
        this.nextValue = 1L;
    }

    public String getDocType() {
        return docType;
    }

    public String getPrefix() {
        return prefix;
    }

    public int getFiscalYear() {
        return fiscalYear;
    }

    public long getNextValue() {
        return nextValue;
    }

    public void setNextValue(long nextValue) {
        this.nextValue = nextValue;
    }

    /** Consumes the current value and advances the counter. Caller must hold a row lock. */
    public long consumeNext() {
        long current = this.nextValue;
        this.nextValue = current + 1;
        return current;
    }
}
