-- V1: shared system core (document numbering).
-- The identity, masterdata, inventory, purchasing, sales, accounting and hrm
-- migrations are added by their respective phases.

CREATE TABLE document_sequences (
    id            UUID        PRIMARY KEY,
    doc_type      VARCHAR(32) NOT NULL,
    prefix        VARCHAR(16) NOT NULL,
    fiscal_year   INTEGER     NOT NULL,
    next_value    BIGINT      NOT NULL DEFAULT 1,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    created_by    UUID,
    updated_by    UUID,
    CONSTRAINT uq_document_sequences_doc_type_year UNIQUE (doc_type, fiscal_year),
    CONSTRAINT ck_document_sequences_next_value_positive CHECK (next_value > 0)
);
