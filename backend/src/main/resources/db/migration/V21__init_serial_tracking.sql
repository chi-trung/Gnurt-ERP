-- V21: Serial Number Tracking & Warranty Lookup - issue #105
-- docs/design/issue-105-serial-warranty-tracking.md

ALTER TABLE products
    ADD COLUMN is_serialized BOOLEAN NOT NULL DEFAULT FALSE;

ALTER TABLE products
    ADD COLUMN warranty_months INTEGER NOT NULL DEFAULT 12;

CREATE TABLE stock_serials (
    id                 UUID         PRIMARY KEY,
    serial_no          VARCHAR(128) NOT NULL,
    product_id         UUID         NOT NULL REFERENCES products (id),
    warehouse_id       UUID         NOT NULL REFERENCES warehouses (id),
    status             VARCHAR(16)  NOT NULL DEFAULT 'IN_STOCK',
    grn_id             UUID,
    supplier_id        UUID,
    do_id              UUID,
    customer_id        UUID,
    received_date      DATE,
    delivered_date     DATE,
    warranty_end_date  DATE,
    notes              VARCHAR(255),
    version            BIGINT       NOT NULL DEFAULT 0,
    created_at         TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at         TIMESTAMPTZ  NOT NULL DEFAULT now(),
    created_by         UUID,
    updated_by         UUID,
    CONSTRAINT uq_stock_serials_serial_no UNIQUE (serial_no),
    CONSTRAINT ck_stock_serials_status CHECK (status IN
        ('IN_STOCK', 'RESERVED', 'DELIVERED', 'RETURNED', 'DEFECTIVE'))
);

CREATE INDEX idx_stock_serials_product ON stock_serials (product_id);
CREATE INDEX idx_stock_serials_warehouse ON stock_serials (warehouse_id);
CREATE INDEX idx_stock_serials_status ON stock_serials (status);
