-- V9: goods receipt notes and supplier bills (docs/03-database-erd.md V4, issue #25)
-- V8__init_purchasing.sql owns purchase requisitions and purchase orders.

CREATE TABLE goods_receipt_notes (
    id            UUID         PRIMARY KEY,
    grn_no        VARCHAR(64)  NOT NULL,
    po_id         UUID         NOT NULL REFERENCES purchase_orders (id),
    supplier_id   UUID         NOT NULL REFERENCES suppliers (id),
    warehouse_id  UUID         NOT NULL REFERENCES warehouses (id),
    receipt_date  DATE         NOT NULL,
    status        VARCHAR(16)  NOT NULL DEFAULT 'DRAFT',
    notes         VARCHAR(255),
    confirmed_by  UUID,
    confirmed_at  TIMESTAMPTZ,
    version       BIGINT       NOT NULL DEFAULT 0,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    created_by    UUID,
    updated_by    UUID,
    CONSTRAINT uq_goods_receipt_notes_no UNIQUE (grn_no),
    CONSTRAINT ck_goods_receipt_notes_status CHECK (status IN ('DRAFT', 'CONFIRMED', 'CANCELLED'))
);

CREATE TABLE goods_receipt_note_lines (
    id            UUID           PRIMARY KEY,
    grn_id        UUID           NOT NULL REFERENCES goods_receipt_notes (id) ON DELETE CASCADE,
    po_line_id    UUID           NOT NULL REFERENCES purchase_order_lines (id),
    product_id    UUID           NOT NULL REFERENCES products (id),
    received_qty  NUMERIC(19, 4) NOT NULL,
    unit_cost     NUMERIC(19, 4) NOT NULL DEFAULT 0,
    CONSTRAINT ck_goods_receipt_note_lines_qty CHECK (received_qty > 0),
    CONSTRAINT uq_goods_receipt_note_lines_po_line UNIQUE (grn_id, po_line_id)
);

CREATE TABLE supplier_bills (
    id                    UUID           PRIMARY KEY,
    bill_no               VARCHAR(64)    NOT NULL,
    supplier_invoice_ref  VARCHAR(64),
    supplier_id           UUID           NOT NULL REFERENCES suppliers (id),
    po_id                 UUID REFERENCES purchase_orders (id),
    grn_id                UUID REFERENCES goods_receipt_notes (id),
    bill_date             DATE           NOT NULL,
    due_date              DATE           NOT NULL,
    status                VARCHAR(20)    NOT NULL DEFAULT 'DRAFT',
    subtotal              NUMERIC(19, 4) NOT NULL DEFAULT 0,
    tax_amount            NUMERIC(19, 4) NOT NULL DEFAULT 0,
    total_amount          NUMERIC(19, 4) NOT NULL DEFAULT 0,
    paid_amount           NUMERIC(19, 4) NOT NULL DEFAULT 0,
    journal_entry_id      UUID,
    version               BIGINT         NOT NULL DEFAULT 0,
    created_at            TIMESTAMPTZ    NOT NULL DEFAULT now(),
    updated_at            TIMESTAMPTZ    NOT NULL DEFAULT now(),
    created_by            UUID,
    updated_by            UUID,
    CONSTRAINT uq_supplier_bills_no UNIQUE (bill_no),
    CONSTRAINT ck_supplier_bills_status CHECK (status IN
        ('DRAFT', 'POSTED', 'PARTIALLY_PAID', 'PAID', 'CANCELLED'))
);

CREATE TABLE supplier_bill_lines (
    id           UUID           PRIMARY KEY,
    bill_id      UUID           NOT NULL REFERENCES supplier_bills (id) ON DELETE CASCADE,
    product_id   UUID REFERENCES products (id),
    description  VARCHAR(255)   NOT NULL,
    qty          NUMERIC(19, 4) NOT NULL,
    unit_price   NUMERIC(19, 4) NOT NULL DEFAULT 0,
    tax_rate     NUMERIC(7, 4)  NOT NULL DEFAULT 0,
    line_total   NUMERIC(19, 4) NOT NULL DEFAULT 0,
    CONSTRAINT ck_supplier_bill_lines_qty CHECK (qty > 0)
);

CREATE INDEX idx_goods_receipt_notes_po ON goods_receipt_notes (po_id);
CREATE INDEX idx_goods_receipt_notes_status ON goods_receipt_notes (status);
CREATE INDEX idx_supplier_bills_supplier ON supplier_bills (supplier_id);
CREATE INDEX idx_supplier_bills_status ON supplier_bills (status);
