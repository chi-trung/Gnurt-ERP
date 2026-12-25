package com.gnurt.erp.modules.accounting.domain;

import com.gnurt.erp.shared.domain.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * Imported bank statement header (V22__init_bank_reconciliation.sql, issue #106).
 */
@Entity
@Table(name = "bank_statements")
public class BankStatement extends AuditableEntity {

    @Column(name = "statement_no", nullable = false, unique = true, length = 64)
    private String statementNo;

    @Column(name = "account_code", nullable = false, length = 32)
    private String accountCode = "1020";

    @Column(name = "file_name", nullable = false)
    private String fileName;

    @Column(name = "imported_at", nullable = false)
    private Instant importedAt = Instant.now();

    @Column(name = "total_lines", nullable = false)
    private int totalLines;

    @Column(name = "matched_lines", nullable = false)
    private int matchedLines;

    protected BankStatement() {
        // JPA
    }

    public BankStatement(String statementNo, String accountCode, String fileName) {
        this.statementNo = statementNo;
        this.accountCode = accountCode == null || accountCode.isBlank() ? "1020" : accountCode;
        this.fileName = fileName;
        this.importedAt = Instant.now();
    }

    public String getStatementNo() {
        return statementNo;
    }

    public String getAccountCode() {
        return accountCode;
    }

    public String getFileName() {
        return fileName;
    }

    public Instant getImportedAt() {
        return importedAt;
    }

    public int getTotalLines() {
        return totalLines;
    }

    public int getMatchedLines() {
        return matchedLines;
    }

    public void updateCounts(int totalLines, int matchedLines) {
        this.totalLines = totalLines;
        this.matchedLines = matchedLines;
    }
}
