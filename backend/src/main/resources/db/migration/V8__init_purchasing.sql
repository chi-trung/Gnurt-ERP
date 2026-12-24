-- V8: purchasing (purchase requisitions + purchase orders) — docs/03-database-erd.md V4, issue #8
-- V1..V7 = shared core, identity, master data, inventory, accounting.

CREATE TABLE purchase_requisitions (
    id            UUID         PRIMARY KEY,
    pr_no         VARCHAR(64)  NOT NULL,
    branch_id     UUID REFERENCES branches (id),
    requester_id  UUID,
    request_date  DATE         NOT NULL,
    needed_date   DATE,
    status        VARCHAR(20)  NOT NULL DEFAULT 'DRAFT',
    notes         VARCHAR(255),
    approved_by   UUID,
    approved_at   TIMESTAMPTZ,
    version       BIGINT       NOT NULL DEFAULT 0,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    created_by    UUID,
    updated_by    UUID,
    CONSTRAINT uq_purchase_requisitions_no UNIQUE (pr_no),
    CONSTRAINT ck_purchase_requisitions_status CHECK (status IN
        ('DRAFT', 'PENDING_APPROVAL', 'APPROVED', 'REJECTED', 'CONVERTED_TO_PO', 'CANCELLED'))
);

CREATE TABLE purchase_requisition_lines (
    id                UUID           PRIMARY KEY,
    pr_id             UUID           NOT NULL REFERENCES purchase_requisitions (id) ON DELETE CASCADE,
    product_id        UUID           NOT NULL REFERENCES products (id),
    qty               NUMERIC(19, 4) NOT NULL,
    estimated_price   NUMERIC(19, 4) NOT NULL DEFAULT 0,
    notes             VARCHAR(255),
    CONSTRAINT ck_purchase_requisition_lines_qty CHECK (qty > 0),
    CONSTRAINT uq_purchase_requisition_lines_product UNIQUE (pr_id, product_id)
);

CREATE TABLE purchase_orders (
    id                UUID           PRIMARY KEY,
    po_no             VARCHAR(64)    NOT NULL,
    pr_id             UUID REFERENCES purchase_requisitions (id),
    supplier_id       UUID           NOT NULL REFERENCES suppliers (id),
    warehouse_id      UUID           NOT NULL REFERENCES warehouses (id),
    order_date        DATE           NOT NULL,
    expected_date     DATE,
    status            VARCHAR(20)    NOT NULL DEFAULT 'DRAFT',
    subtotal          NUMERIC(19, 4) NOT NULL DEFAULT 0,
    discount_amount   NUMERIC(19, 4) NOT NULL DEFAULT 0,
    tax_amount        NUMERIC(19, 4) NOT NULL DEFAULT 0,
    total_amount      NUMERIC(19, 4) NOT NULL DEFAULT 0,
    notes             VARCHAR(255),
    approved_by       UUID,
    approved_at       TIMESTAMPTZ,
    version           BIGINT         NOT NULL DEFAULT 0,
    created_at        TIMESTAMPTZ    NOT NULL DEFAULT now(),
    updated_at        TIMESTAMPTZ    NOT NULL DEFAULT now(),
    created_by        UUID,
    updated_by        UUID,
    CONSTRAINT uq_purchase_orders_no UNIQUE (po_no),
    CONSTRAINT ck_purchase_orders_status CHECK (status IN
        ('DRAFT', 'PENDING_APPROVAL', 'APPROVED', 'REJECTED', 'PARTIALLY_RECEIVED', 'RECEIVED', 'CLOSED', 'CANCELLED'))
);

CREATE TABLE purchase_order_lines (
    id              UUID           PRIMARY KEY,
    po_id           UUID           NOT NULL REFERENCES purchase_orders (id) ON DELETE CASCADE,
    product_id      UUID           NOT NULL REFERENCES products (id),
    ordered_qty     NUMERIC(19, 4) NOT NULL,
    received_qty    NUMERIC(19, 4) NOT NULL DEFAULT 0,
    unit_price      NUMERIC(19, 4) NOT NULL DEFAULT 0,
    discount_rate   NUMERIC(7, 4)  NOT NULL DEFAULT 0,
    tax_rate        NUMERIC(7, 4)  NOT NULL DEFAULT 0,
    line_total      NUMERIC(19, 4) NOT NULL DEFAULT 0,
    CONSTRAINT ck_purchase_order_lines_qty CHECK (ordered_qty > 0),
    CONSTRAINT ck_purchase_order_lines_received CHECK (received_qty >= 0),
    CONSTRAINT uq_purchase_order_lines_product UNIQUE (po_id, product_id)
);

CREATE INDEX idx_purchase_requisitions_status ON purchase_requisitions (status);
CREATE INDEX idx_purchase_orders_status ON purchase_orders (status);
CREATE INDEX idx_purchase_orders_supplier ON purchase_orders (supplier_id);
