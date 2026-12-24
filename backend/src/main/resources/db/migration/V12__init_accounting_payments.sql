-- V12: unified AR receipts / AP payments with allocations (docs/03-database-erd.md V6, issue #27)
-- V7__init_accounting.sql owns fiscal periods and journal entries; idempotency_keys exists since V2.

CREATE TABLE payments (
    id                UUID           PRIMARY KEY,
    payment_no        VARCHAR(64)    NOT NULL,
    payment_type      VARCHAR(16)    NOT NULL,
    partner_type      VARCHAR(16)    NOT NULL,
    partner_id        UUID           NOT NULL,
    payment_date      DATE           NOT NULL,
    payment_method    VARCHAR(16)    NOT NULL,
    amount            NUMERIC(19, 4) NOT NULL,
    reference_note    VARCHAR(255),
    status            VARCHAR(16)    NOT NULL DEFAULT 'DRAFT',
    journal_entry_id  UUID,
    version           BIGINT         NOT NULL DEFAULT 0,
    created_at        TIMESTAMPTZ    NOT NULL DEFAULT now(),
    updated_at        TIMESTAMPTZ    NOT NULL DEFAULT now(),
    created_by        UUID,
    updated_by        UUID,
    CONSTRAINT uq_payments_no UNIQUE (payment_no),
    CONSTRAINT ck_payments_type CHECK (payment_type IN ('RECEIPT', 'PAYMENT')),
    CONSTRAINT ck_payments_partner_type CHECK (partner_type IN ('CUSTOMER', 'SUPPLIER')),
    CONSTRAINT ck_payments_method CHECK (payment_method IN ('CASH', 'BANK_TRANSFER')),
    CONSTRAINT ck_payments_status CHECK (status IN ('DRAFT', 'POSTED', 'CANCELLED')),
    CONSTRAINT ck_payments_amount_positive CHECK (amount > 0)
);

CREATE TABLE payment_allocations (
    id                UUID           PRIMARY KEY,
    payment_id        UUID           NOT NULL REFERENCES payments (id) ON DELETE CASCADE,
    target_type       VARCHAR(16)    NOT NULL,
    target_id         UUID           NOT NULL,
    allocated_amount  NUMERIC(19, 4) NOT NULL,
    CONSTRAINT ck_payment_allocations_target CHECK (target_type IN ('SALES_INVOICE', 'SUPPLIER_BILL')),
    CONSTRAINT ck_payment_allocations_amount_positive CHECK (allocated_amount > 0),
    CONSTRAINT uq_payment_allocations_target UNIQUE (payment_id, target_type, target_id)
);

CREATE INDEX idx_payments_partner ON payments (partner_type, partner_id);
CREATE INDEX idx_payments_status ON payments (status);
