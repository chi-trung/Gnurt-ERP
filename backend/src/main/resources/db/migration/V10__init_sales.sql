-- V10: sales (quotations + sales orders with stock reservation) — docs/03-database-erd.md V5, issue #11
-- V1..V9 = shared core, identity, master data, inventory, accounting, purchasing.

CREATE TABLE quotations (
    id               UUID           PRIMARY KEY,
    qt_no            VARCHAR(64)    NOT NULL,
    customer_id      UUID           NOT NULL REFERENCES customers (id),
    salesperson_id   UUID,
    quote_date       DATE           NOT NULL,
    valid_until      DATE,
    status           VARCHAR(20)    NOT NULL DEFAULT 'DRAFT',
    subtotal         NUMERIC(19, 4) NOT NULL DEFAULT 0,
    discount_amount  NUMERIC(19, 4) NOT NULL DEFAULT 0,
    tax_amount       NUMERIC(19, 4) NOT NULL DEFAULT 0,
    total_amount     NUMERIC(19, 4) NOT NULL DEFAULT 0,
    notes            VARCHAR(255),
    version          BIGINT         NOT NULL DEFAULT 0,
    created_at       TIMESTAMPTZ    NOT NULL DEFAULT now(),
    updated_at       TIMESTAMPTZ    NOT NULL DEFAULT now(),
    created_by       UUID,
    updated_by       UUID,
    CONSTRAINT uq_quotations_no UNIQUE (qt_no),
    CONSTRAINT ck_quotations_status CHECK (status IN
        ('DRAFT', 'SENT', 'ACCEPTED', 'REJECTED', 'EXPIRED', 'CANCELLED', 'CONVERTED_TO_SO'))
);

CREATE TABLE quotation_lines (
    id             UUID           PRIMARY KEY,
    qt_id          UUID           NOT NULL REFERENCES quotations (id) ON DELETE CASCADE,
    product_id     UUID           NOT NULL REFERENCES products (id),
    qty            NUMERIC(19, 4) NOT NULL,
    unit_price     NUMERIC(19, 4) NOT NULL DEFAULT 0,
    discount_rate  NUMERIC(7, 4)  NOT NULL DEFAULT 0,
    tax_rate       NUMERIC(7, 4)  NOT NULL DEFAULT 0,
    line_total     NUMERIC(19, 4) NOT NULL DEFAULT 0,
    CONSTRAINT ck_quotation_lines_qty CHECK (qty > 0),
    CONSTRAINT uq_quotation_lines_product UNIQUE (qt_id, product_id)
);

CREATE TABLE sales_orders (
    id                      UUID           PRIMARY KEY,
    so_no                   VARCHAR(64)    NOT NULL,
    qt_id                   UUID REFERENCES quotations (id),
    customer_id             UUID           NOT NULL REFERENCES customers (id),
    warehouse_id            UUID           NOT NULL REFERENCES warehouses (id),
    salesperson_id          UUID,
    order_date              DATE           NOT NULL,
    expected_delivery_date  DATE,
    status                  VARCHAR(24)    NOT NULL DEFAULT 'DRAFT',
    subtotal                NUMERIC(19, 4) NOT NULL DEFAULT 0,
    discount_amount         NUMERIC(19, 4) NOT NULL DEFAULT 0,
    tax_amount              NUMERIC(19, 4) NOT NULL DEFAULT 0,
    total_amount            NUMERIC(19, 4) NOT NULL DEFAULT 0,
    notes                   VARCHAR(255),
    approved_by             UUID,
    approved_at             TIMESTAMPTZ,
    version                 BIGINT         NOT NULL DEFAULT 0,
    created_at              TIMESTAMPTZ    NOT NULL DEFAULT now(),
    updated_at              TIMESTAMPTZ    NOT NULL DEFAULT now(),
    created_by              UUID,
    updated_by              UUID,
    CONSTRAINT uq_sales_orders_no UNIQUE (so_no),
    CONSTRAINT ck_sales_orders_status CHECK (status IN
        ('DRAFT', 'PENDING_APPROVAL', 'APPROVED', 'REJECTED', 'PARTIALLY_DELIVERED',
         'DELIVERED', 'CLOSED', 'CANCELLED'))
);

CREATE TABLE sales_order_lines (
    id             UUID           PRIMARY KEY,
    so_id          UUID           NOT NULL REFERENCES sales_orders (id) ON DELETE CASCADE,
    product_id     UUID           NOT NULL REFERENCES products (id),
    ordered_qty    NUMERIC(19, 4) NOT NULL,
    reserved_qty   NUMERIC(19, 4) NOT NULL DEFAULT 0,
    delivered_qty  NUMERIC(19, 4) NOT NULL DEFAULT 0,
    unit_price     NUMERIC(19, 4) NOT NULL DEFAULT 0,
    discount_rate  NUMERIC(7, 4)  NOT NULL DEFAULT 0,
    tax_rate       NUMERIC(7, 4)  NOT NULL DEFAULT 0,
    line_total     NUMERIC(19, 4) NOT NULL DEFAULT 0,
    CONSTRAINT ck_sales_order_lines_qty CHECK (ordered_qty > 0),
    CONSTRAINT uq_sales_order_lines_product UNIQUE (so_id, product_id)
);

CREATE INDEX idx_quotations_status ON quotations (status);
CREATE INDEX idx_sales_orders_status ON sales_orders (status);
CREATE INDEX idx_sales_orders_customer ON sales_orders (customer_id);
