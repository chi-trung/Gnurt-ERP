-- V18: RFQ & Supplier Bid Comparison Matrix - issue #102
-- docs/design/issue-102-rfq-bid-comparison.md

CREATE TABLE rfqs (
    id             UUID          PRIMARY KEY,
    rfq_no         VARCHAR(64)   NOT NULL,
    pr_id          UUID REFERENCES purchase_requisitions (id),
    title          VARCHAR(200)  NOT NULL,
    deadline_date  DATE          NOT NULL,
    status         VARCHAR(16)   NOT NULL DEFAULT 'DRAFT',
    awarded_bid_id UUID,
    awarded_po_id  UUID,
    notes          VARCHAR(255),
    version        BIGINT        NOT NULL DEFAULT 0,
    created_at     TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ   NOT NULL DEFAULT now(),
    created_by     UUID,
    updated_by     UUID,
    CONSTRAINT uq_rfqs_no UNIQUE (rfq_no),
    CONSTRAINT ck_rfqs_status CHECK (status IN ('DRAFT', 'OPEN', 'AWARDED', 'CANCELLED'))
);

CREATE INDEX idx_rfqs_pr ON rfqs (pr_id);
CREATE INDEX idx_rfqs_status ON rfqs (status);

CREATE TABLE rfq_lines (
    id          UUID           PRIMARY KEY,
    rfq_id      UUID           NOT NULL REFERENCES rfqs (id) ON DELETE CASCADE,
    product_id  UUID           NOT NULL REFERENCES products (id),
    qty         NUMERIC(19, 4) NOT NULL,
    uom_code    VARCHAR(32),
    notes       VARCHAR(255),
    CONSTRAINT ck_rfq_lines_qty CHECK (qty > 0)
);

CREATE INDEX idx_rfq_lines_rfq ON rfq_lines (rfq_id);

CREATE TABLE rfq_bids (
    id              UUID           PRIMARY KEY,
    rfq_id          UUID           NOT NULL REFERENCES rfqs (id) ON DELETE CASCADE,
    supplier_id     UUID           NOT NULL REFERENCES suppliers (id),
    currency        VARCHAR(8)     NOT NULL DEFAULT 'VND',
    lead_time_days  INTEGER        NOT NULL DEFAULT 0,
    payment_terms   VARCHAR(128),
    status          VARCHAR(16)    NOT NULL DEFAULT 'SUBMITTED',
    total_amount    NUMERIC(19, 4) NOT NULL DEFAULT 0,
    score           NUMERIC(7, 4),
    notes           VARCHAR(255),
    created_at      TIMESTAMPTZ    NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ    NOT NULL DEFAULT now(),
    created_by      UUID,
    updated_by      UUID,
    CONSTRAINT uq_rfq_bids_supplier UNIQUE (rfq_id, supplier_id),
    CONSTRAINT ck_rfq_bids_status CHECK (status IN ('SUBMITTED', 'AWARDED', 'REJECTED')),
    CONSTRAINT ck_rfq_bids_lead_time CHECK (lead_time_days >= 0)
);

CREATE INDEX idx_rfq_bids_rfq ON rfq_bids (rfq_id);

CREATE TABLE rfq_bid_lines (
    id           UUID           PRIMARY KEY,
    bid_id       UUID           NOT NULL REFERENCES rfq_bids (id) ON DELETE CASCADE,
    rfq_line_id  UUID           NOT NULL REFERENCES rfq_lines (id) ON DELETE CASCADE,
    unit_price   NUMERIC(19, 4) NOT NULL DEFAULT 0,
    tax_rate     NUMERIC(7, 4)  NOT NULL DEFAULT 0,
    line_total   NUMERIC(19, 4) NOT NULL DEFAULT 0,
    CONSTRAINT uq_rfq_bid_lines_line UNIQUE (bid_id, rfq_line_id),
    CONSTRAINT ck_rfq_bid_lines_price CHECK (unit_price >= 0)
);

CREATE INDEX idx_rfq_bid_lines_bid ON rfq_bid_lines (bid_id);
