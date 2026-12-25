-- V22: Bank Statement CSV Import & Auto-Reconciliation - issue #106
-- docs/design/issue-106-bank-reconciliation.md

CREATE TABLE bank_statements (
    id             UUID         PRIMARY KEY,
    statement_no   VARCHAR(64)  NOT NULL,
    account_code   VARCHAR(32)  NOT NULL DEFAULT '1020',
    file_name      VARCHAR(255) NOT NULL,
    imported_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    total_lines    INTEGER      NOT NULL DEFAULT 0,
    matched_lines  INTEGER      NOT NULL DEFAULT 0,
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    created_by     UUID,
    updated_by     UUID,
    CONSTRAINT uq_bank_statements_no UNIQUE (statement_no)
);

CREATE INDEX idx_bank_statements_imported ON bank_statements (imported_at DESC);

CREATE TABLE bank_statement_lines (
    id                 UUID           PRIMARY KEY,
    statement_id       UUID           NOT NULL REFERENCES bank_statements (id) ON DELETE CASCADE,
    tx_date            DATE           NOT NULL,
    reference          VARCHAR(128),
    description        VARCHAR(255),
    amount             NUMERIC(19, 4) NOT NULL,
    match_status       VARCHAR(16)    NOT NULL DEFAULT 'UNMATCHED',
    suggested_doc_type VARCHAR(24),
    suggested_doc_id   UUID,
    suggested_doc_no   VARCHAR(64),
    confidence         NUMERIC(5, 2),
    payment_id         UUID,
    created_at         TIMESTAMPTZ    NOT NULL DEFAULT now(),
    updated_at         TIMESTAMPTZ    NOT NULL DEFAULT now(),
    created_by         UUID,
    updated_by         UUID,
    CONSTRAINT ck_bank_statement_lines_status CHECK (match_status IN
        ('UNMATCHED', 'SUGGESTED', 'RECONCILED', 'IGNORED')),
    CONSTRAINT ck_bank_statement_lines_doc_type CHECK (suggested_doc_type IS NULL OR suggested_doc_type IN
        ('SALES_INVOICE', 'SUPPLIER_BILL')),
    CONSTRAINT ck_bank_statement_lines_amount CHECK (amount <> 0)
);

CREATE INDEX idx_bank_statement_lines_statement ON bank_statement_lines (statement_id);
CREATE INDEX idx_bank_statement_lines_status ON bank_statement_lines (match_status);
