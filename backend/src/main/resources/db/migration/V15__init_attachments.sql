-- V15: Document attachments metadata stored in MinIO (issue #34)
-- File bytes live in object storage; this table keeps the verified metadata and links the
-- attachment to any business document through a generic (entity_type, entity_id) reference.

CREATE TABLE document_attachments (
    id               UUID         PRIMARY KEY,
    entity_type      VARCHAR(32)  NOT NULL,
    entity_id        UUID         NOT NULL,
    file_name        VARCHAR(255) NOT NULL,
    content_type     VARCHAR(128) NOT NULL,
    size_bytes       BIGINT       NOT NULL,
    storage_bucket   VARCHAR(64)  NOT NULL,
    storage_key      VARCHAR(512) NOT NULL,
    checksum_sha256  VARCHAR(64)  NOT NULL,
    uploaded_by      UUID,
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    created_by       UUID,
    updated_by       UUID,
    CONSTRAINT uq_document_attachments_storage_key UNIQUE (storage_key),
    CONSTRAINT ck_document_attachments_size CHECK (size_bytes > 0),
    CONSTRAINT ck_document_attachments_entity_type CHECK (entity_type IN (
        'PO', 'PR', 'GRN', 'SO', 'DO', 'INVOICE', 'BILL', 'PAYMENT', 'ADJUSTMENT', 'TRANSFER',
        'CUSTOMER', 'SUPPLIER', 'PRODUCT', 'EMPLOYEE', 'LEAVE_REQUEST', 'PAYROLL_RUN',
        'JOURNAL_ENTRY', 'OTHER'))
);

CREATE INDEX idx_document_attachments_entity ON document_attachments (entity_type, entity_id);
CREATE INDEX idx_document_attachments_created ON document_attachments (created_at DESC);
