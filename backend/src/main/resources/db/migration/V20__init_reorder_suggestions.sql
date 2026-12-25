-- V20: Auto-Reorder Scanner & Draft PR Suggestions - issue #104
-- docs/design/issue-104-auto-reorder-scanner.md

ALTER TABLE products
    ADD COLUMN max_stock_level NUMERIC(19, 4);

ALTER TABLE products
    ADD COLUMN preferred_supplier_id UUID REFERENCES suppliers (id);

CREATE TABLE reorder_suggestions (
    id                     UUID           PRIMARY KEY,
    warehouse_id           UUID           NOT NULL REFERENCES warehouses (id),
    product_id             UUID           NOT NULL REFERENCES products (id),
    preferred_supplier_id  UUID,
    available_qty          NUMERIC(19, 4) NOT NULL DEFAULT 0,
    incoming_po_qty        NUMERIC(19, 4) NOT NULL DEFAULT 0,
    min_stock_level        NUMERIC(19, 4) NOT NULL DEFAULT 0,
    max_stock_level        NUMERIC(19, 4),
    suggested_qty          NUMERIC(19, 4) NOT NULL DEFAULT 0,
    status                 VARCHAR(24)    NOT NULL DEFAULT 'OPEN',
    generated_pr_id        UUID,
    created_at             TIMESTAMPTZ    NOT NULL DEFAULT now(),
    updated_at             TIMESTAMPTZ    NOT NULL DEFAULT now(),
    created_by             UUID,
    updated_by             UUID,
    CONSTRAINT ck_reorder_suggestions_status CHECK (status IN ('OPEN', 'CONVERTED', 'DISMISSED'))
);

-- Only one OPEN suggestion per (warehouse, product) at a time
CREATE UNIQUE INDEX uq_reorder_suggestions_open
    ON reorder_suggestions (warehouse_id, product_id)
    WHERE status = 'OPEN';

CREATE INDEX idx_reorder_suggestions_status ON reorder_suggestions (status);
CREATE INDEX idx_reorder_suggestions_warehouse ON reorder_suggestions (warehouse_id);
