-- V5: inventory engine (stock balances + append-only stock ledger)
-- V1..V4 = shared core, identity, master data core, master data partners.

CREATE TABLE stock_balances (
    id              UUID           PRIMARY KEY,
    warehouse_id    UUID           NOT NULL REFERENCES warehouses (id),
    product_id      UUID           NOT NULL REFERENCES products (id),
    on_hand_qty     NUMERIC(19, 4) NOT NULL DEFAULT 0,
    reserved_qty    NUMERIC(19, 4) NOT NULL DEFAULT 0,
    moving_avg_cost NUMERIC(19, 4) NOT NULL DEFAULT 0,
    version         BIGINT         NOT NULL DEFAULT 0,
    created_at      TIMESTAMPTZ    NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ    NOT NULL DEFAULT now(),
    created_by      UUID,
    updated_by      UUID,
    CONSTRAINT uq_stock_balances_warehouse_product UNIQUE (warehouse_id, product_id),
    CONSTRAINT ck_stock_balances_on_hand_non_negative CHECK (on_hand_qty >= 0),
    CONSTRAINT ck_stock_balances_reserved_non_negative CHECK (reserved_qty >= 0),
    CONSTRAINT ck_stock_balances_available_non_negative CHECK (on_hand_qty >= reserved_qty)
);

CREATE INDEX idx_stock_balances_product ON stock_balances (product_id);

-- Append-only movement log: no updated_* columns, rows are never modified or deleted.
CREATE TABLE stock_ledger (
    id              UUID           PRIMARY KEY,
    warehouse_id    UUID           NOT NULL REFERENCES warehouses (id),
    product_id      UUID           NOT NULL REFERENCES products (id),
    movement_type   VARCHAR(16)    NOT NULL,
    qty_delta       NUMERIC(19, 4) NOT NULL,
    unit_cost       NUMERIC(19, 4) NOT NULL DEFAULT 0,
    total_cost      NUMERIC(19, 4) NOT NULL DEFAULT 0,
    balance_after   NUMERIC(19, 4) NOT NULL,
    avg_cost_after  NUMERIC(19, 4) NOT NULL DEFAULT 0,
    reference_type  VARCHAR(32),
    reference_id    UUID,
    reference_no    VARCHAR(64),
    movement_date   TIMESTAMPTZ    NOT NULL,
    notes           VARCHAR(255),
    created_at      TIMESTAMPTZ    NOT NULL DEFAULT now(),
    created_by      UUID,
    CONSTRAINT ck_stock_ledger_movement_type CHECK (movement_type IN
        ('IN', 'OUT', 'TRANSFER_IN', 'TRANSFER_OUT', 'ADJ_IN', 'ADJ_OUT', 'RETURN_IN', 'OPENING'))
);

CREATE INDEX idx_stock_ledger_wh_product_date ON stock_ledger (warehouse_id, product_id, movement_date DESC);
CREATE INDEX idx_stock_ledger_reference ON stock_ledger (reference_type, reference_id);
