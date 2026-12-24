-- V6: stock transfers and stock adjustments (docs/03-database-erd.md V3, issue #24)
-- V5__init_inventory.sql owns stock_balances and stock_ledger.

CREATE TABLE stock_transfers (
    id                 UUID         PRIMARY KEY,
    transfer_no        VARCHAR(64)  NOT NULL,
    from_warehouse_id  UUID         NOT NULL REFERENCES warehouses (id),
    to_warehouse_id    UUID         NOT NULL REFERENCES warehouses (id),
    transfer_date      DATE         NOT NULL,
    status             VARCHAR(16)  NOT NULL DEFAULT 'DRAFT',
    notes              VARCHAR(255),
    version            BIGINT       NOT NULL DEFAULT 0,
    created_at         TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at         TIMESTAMPTZ  NOT NULL DEFAULT now(),
    created_by         UUID,
    updated_by         UUID,
    CONSTRAINT uq_stock_transfers_no UNIQUE (transfer_no),
    CONSTRAINT ck_stock_transfers_status CHECK (status IN ('DRAFT', 'COMPLETED', 'CANCELLED')),
    CONSTRAINT ck_stock_transfers_warehouses CHECK (from_warehouse_id <> to_warehouse_id)
);

CREATE TABLE stock_transfer_lines (
    id            UUID           PRIMARY KEY,
    transfer_id   UUID           NOT NULL REFERENCES stock_transfers (id) ON DELETE CASCADE,
    product_id    UUID           NOT NULL REFERENCES products (id),
    qty           NUMERIC(19, 4) NOT NULL,
    unit_cost     NUMERIC(19, 4) NOT NULL DEFAULT 0,
    CONSTRAINT ck_stock_transfer_lines_qty CHECK (qty > 0),
    CONSTRAINT uq_stock_transfer_lines_product UNIQUE (transfer_id, product_id)
);

CREATE TABLE stock_adjustments (
    id               UUID         PRIMARY KEY,
    adjustment_no    VARCHAR(64)  NOT NULL,
    warehouse_id     UUID         NOT NULL REFERENCES warehouses (id),
    adjustment_date  DATE         NOT NULL,
    reason           VARCHAR(255) NOT NULL,
    status           VARCHAR(20)  NOT NULL DEFAULT 'DRAFT',
    approved_by      UUID,
    approved_at      TIMESTAMPTZ,
    version          BIGINT       NOT NULL DEFAULT 0,
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    created_by       UUID,
    updated_by       UUID,
    CONSTRAINT uq_stock_adjustments_no UNIQUE (adjustment_no),
    CONSTRAINT ck_stock_adjustments_status CHECK (status IN
        ('DRAFT', 'PENDING_APPROVAL', 'APPROVED', 'REJECTED', 'CANCELLED')),
    CONSTRAINT ck_stock_adjustments_reason CHECK (length(trim(reason)) > 0)
);

CREATE TABLE stock_adjustment_lines (
    id              UUID           PRIMARY KEY,
    adjustment_id   UUID           NOT NULL REFERENCES stock_adjustments (id) ON DELETE CASCADE,
    product_id      UUID           NOT NULL REFERENCES products (id),
    system_qty      NUMERIC(19, 4) NOT NULL DEFAULT 0,
    counted_qty     NUMERIC(19, 4) NOT NULL DEFAULT 0,
    variance_qty    NUMERIC(19, 4) NOT NULL DEFAULT 0,
    unit_cost       NUMERIC(19, 4) NOT NULL DEFAULT 0,
    CONSTRAINT ck_stock_adjustment_lines_counted CHECK (counted_qty >= 0),
    CONSTRAINT uq_stock_adjustment_lines_product UNIQUE (adjustment_id, product_id)
);

CREATE INDEX idx_stock_transfers_status ON stock_transfers (status);
CREATE INDEX idx_stock_adjustments_status ON stock_adjustments (status);
