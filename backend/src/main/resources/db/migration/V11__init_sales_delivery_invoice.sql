-- V11: delivery orders, sales invoices and sales returns — docs/03-database-erd.md V5, issue #29
-- V10__init_sales.sql owns quotations and sales orders.

CREATE TABLE delivery_orders (
    id                UUID         PRIMARY KEY,
    do_no             VARCHAR(64)  NOT NULL,
    so_id             UUID         NOT NULL REFERENCES sales_orders (id),
    customer_id       UUID         NOT NULL REFERENCES customers (id),
    warehouse_id      UUID         NOT NULL REFERENCES warehouses (id),
    delivery_date     DATE         NOT NULL,
    status            VARCHAR(16)  NOT NULL DEFAULT 'DRAFT',
    shipping_address  VARCHAR(255),
    notes             VARCHAR(255),
    confirmed_by      UUID,
    confirmed_at      TIMESTAMPTZ,
    version           BIGINT       NOT NULL DEFAULT 0,
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at        TIMESTAMPTZ  NOT NULL DEFAULT now(),
    created_by        UUID,
    updated_by        UUID,
    CONSTRAINT uq_delivery_orders_no UNIQUE (do_no),
    CONSTRAINT ck_delivery_orders_status CHECK (status IN ('DRAFT', 'CONFIRMED', 'CANCELLED'))
);

CREATE TABLE delivery_order_lines (
    id             UUID           PRIMARY KEY,
    do_id          UUID           NOT NULL REFERENCES delivery_orders (id) ON DELETE CASCADE,
    so_line_id     UUID           NOT NULL REFERENCES sales_order_lines (id),
    product_id     UUID           NOT NULL REFERENCES products (id),
    delivered_qty  NUMERIC(19, 4) NOT NULL,
    unit_cost      NUMERIC(19, 4) NOT NULL DEFAULT 0,
    CONSTRAINT ck_delivery_order_lines_qty CHECK (delivered_qty > 0),
    CONSTRAINT uq_delivery_order_lines_so_line UNIQUE (do_id, so_line_id)
);

CREATE TABLE sales_invoices (
    id              UUID           PRIMARY KEY,
    invoice_no      VARCHAR(64)    NOT NULL,
    customer_id     UUID           NOT NULL REFERENCES customers (id),
    so_id           UUID REFERENCES sales_orders (id),
    do_id           UUID REFERENCES delivery_orders (id),
    invoice_date    DATE           NOT NULL,
    due_date        DATE           NOT NULL,
    status          VARCHAR(20)    NOT NULL DEFAULT 'DRAFT',
    subtotal        NUMERIC(19, 4) NOT NULL DEFAULT 0,
    discount_amount NUMERIC(19, 4) NOT NULL DEFAULT 0,
    tax_amount      NUMERIC(19, 4) NOT NULL DEFAULT 0,
    total_amount    NUMERIC(19, 4) NOT NULL DEFAULT 0,
    paid_amount     NUMERIC(19, 4) NOT NULL DEFAULT 0,
    journal_entry_id UUID,
    version         BIGINT         NOT NULL DEFAULT 0,
    created_at      TIMESTAMPTZ    NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ    NOT NULL DEFAULT now(),
    created_by      UUID,
    updated_by      UUID,
    CONSTRAINT uq_sales_invoices_no UNIQUE (invoice_no),
    CONSTRAINT ck_sales_invoices_status CHECK (status IN
        ('DRAFT', 'POSTED', 'PARTIALLY_PAID', 'PAID', 'CANCELLED'))
);

CREATE TABLE sales_invoice_lines (
    id             UUID           PRIMARY KEY,
    invoice_id     UUID           NOT NULL REFERENCES sales_invoices (id) ON DELETE CASCADE,
    product_id     UUID REFERENCES products (id),
    description    VARCHAR(255)   NOT NULL,
    qty            NUMERIC(19, 4) NOT NULL,
    unit_price     NUMERIC(19, 4) NOT NULL DEFAULT 0,
    discount_rate  NUMERIC(7, 4)  NOT NULL DEFAULT 0,
    tax_rate       NUMERIC(7, 4)  NOT NULL DEFAULT 0,
    line_total     NUMERIC(19, 4) NOT NULL DEFAULT 0,
    CONSTRAINT ck_sales_invoice_lines_qty CHECK (qty > 0)
);

CREATE TABLE sales_returns (
    id           UUID         PRIMARY KEY,
    return_no    VARCHAR(64)  NOT NULL,
    do_id        UUID         NOT NULL REFERENCES delivery_orders (id),
    customer_id  UUID         NOT NULL REFERENCES customers (id),
    warehouse_id UUID         NOT NULL REFERENCES warehouses (id),
    return_date  DATE         NOT NULL,
    reason       VARCHAR(255) NOT NULL,
    status       VARCHAR(20)  NOT NULL DEFAULT 'DRAFT',
    approved_by  UUID,
    approved_at  TIMESTAMPTZ,
    version      BIGINT       NOT NULL DEFAULT 0,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    created_by   UUID,
    updated_by   UUID,
    CONSTRAINT uq_sales_returns_no UNIQUE (return_no),
    CONSTRAINT ck_sales_returns_status CHECK (status IN
        ('DRAFT', 'PENDING_APPROVAL', 'APPROVED', 'RECEIVED', 'CANCELLED')),
    CONSTRAINT ck_sales_returns_reason CHECK (length(trim(reason)) > 0)
);

CREATE TABLE sales_return_lines (
    id            UUID           PRIMARY KEY,
    return_id     UUID           NOT NULL REFERENCES sales_returns (id) ON DELETE CASCADE,
    do_line_id    UUID           NOT NULL REFERENCES delivery_order_lines (id),
    product_id    UUID           NOT NULL REFERENCES products (id),
    returned_qty  NUMERIC(19, 4) NOT NULL,
    unit_cost     NUMERIC(19, 4) NOT NULL DEFAULT 0,
    CONSTRAINT ck_sales_return_lines_qty CHECK (returned_qty > 0),
    CONSTRAINT uq_sales_return_lines_do_line UNIQUE (return_id, do_line_id)
);

CREATE INDEX idx_delivery_orders_so ON delivery_orders (so_id);
CREATE INDEX idx_sales_invoices_customer ON sales_invoices (customer_id);
CREATE INDEX idx_sales_returns_do ON sales_returns (do_id);
