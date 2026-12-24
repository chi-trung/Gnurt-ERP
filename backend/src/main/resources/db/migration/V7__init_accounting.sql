-- V7: accounting core (fiscal periods, journal entries/lines) — docs/03-database-erd.md V6, issue #10
-- V1..V6 = shared core, identity, master data, inventory.

CREATE TABLE fiscal_periods (
    id          UUID         PRIMARY KEY,
    code        VARCHAR(16)  NOT NULL,
    start_date  DATE         NOT NULL,
    end_date    DATE         NOT NULL,
    status      VARCHAR(8)   NOT NULL DEFAULT 'OPEN',
    closed_by   UUID,
    closed_at   TIMESTAMPTZ,
    version     BIGINT       NOT NULL DEFAULT 0,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    created_by  UUID,
    updated_by  UUID,
    CONSTRAINT uq_fiscal_periods_code UNIQUE (code),
    CONSTRAINT ck_fiscal_periods_status CHECK (status IN ('OPEN', 'CLOSED')),
    CONSTRAINT ck_fiscal_periods_range CHECK (end_date >= start_date)
);

CREATE TABLE journal_entries (
    id                UUID         PRIMARY KEY,
    entry_no          VARCHAR(64)  NOT NULL,
    fiscal_period_id  UUID REFERENCES fiscal_periods (id),
    posting_date      DATE         NOT NULL,
    description       VARCHAR(255) NOT NULL,
    source_type       VARCHAR(32)  NOT NULL,
    source_id         UUID,
    source_no         VARCHAR(64),
    status            VARCHAR(16)  NOT NULL DEFAULT 'DRAFT',
    reversed_by_id    UUID REFERENCES journal_entries (id),
    posted_by         UUID,
    posted_at         TIMESTAMPTZ,
    version           BIGINT       NOT NULL DEFAULT 0,
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at        TIMESTAMPTZ  NOT NULL DEFAULT now(),
    created_by        UUID,
    updated_by        UUID,
    CONSTRAINT uq_journal_entries_no UNIQUE (entry_no),
    CONSTRAINT ck_journal_entries_status CHECK (status IN ('DRAFT', 'POSTED')),
    CONSTRAINT ck_journal_entries_source CHECK (source_type IN
        ('MANUAL', 'GRN', 'BILL', 'SUPPLIER_PAYMENT', 'DO', 'INVOICE',
         'CUSTOMER_RECEIPT', 'SALES_RETURN', 'STOCK_ADJ', 'PAYROLL'))
);

CREATE TABLE journal_lines (
    id            UUID           PRIMARY KEY,
    entry_id      UUID           NOT NULL REFERENCES journal_entries (id) ON DELETE CASCADE,
    account_id    UUID           NOT NULL REFERENCES accounts (id),
    partner_type  VARCHAR(16),
    partner_id    UUID,
    debit         NUMERIC(19, 4) NOT NULL DEFAULT 0,
    credit        NUMERIC(19, 4) NOT NULL DEFAULT 0,
    line_note     VARCHAR(255),
    CONSTRAINT ck_journal_lines_non_negative CHECK (debit >= 0 AND credit >= 0),
    CONSTRAINT ck_journal_lines_one_side CHECK ((debit > 0 AND credit = 0) OR (credit > 0 AND debit = 0))
);

CREATE INDEX idx_journal_lines_account_entry ON journal_lines (account_id, entry_id);
CREATE INDEX idx_journal_lines_partner ON journal_lines (partner_type, partner_id);
CREATE INDEX idx_journal_entries_posting_date ON journal_entries (posting_date);
CREATE INDEX idx_journal_entries_source ON journal_entries (source_type, source_id);
