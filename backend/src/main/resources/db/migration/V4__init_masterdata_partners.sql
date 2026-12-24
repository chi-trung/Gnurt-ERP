-- V4: products, customers and suppliers (docs/03-database-erd.md V2 — masterdata)
-- Depends on V3 (categories, uoms, taxes).

CREATE TABLE products (
    id               UUID           PRIMARY KEY,
    sku              VARCHAR(64)    NOT NULL,
    barcode          VARCHAR(64),
    name             VARCHAR(255)   NOT NULL,
    category_id      UUID           NOT NULL REFERENCES categories (id),
    uom_id           UUID           NOT NULL REFERENCES uoms (id),
    default_tax_id   UUID REFERENCES taxes (id),
    standard_cost    NUMERIC(19, 4) NOT NULL DEFAULT 0,
    sale_price       NUMERIC(19, 4) NOT NULL DEFAULT 0,
    min_stock_level  NUMERIC(19, 4) NOT NULL DEFAULT 0,
    image_url        VARCHAR(512),
    is_active        BOOLEAN        NOT NULL DEFAULT TRUE,
    version          BIGINT         NOT NULL DEFAULT 0,
    created_at       TIMESTAMPTZ    NOT NULL DEFAULT now(),
    updated_at       TIMESTAMPTZ    NOT NULL DEFAULT now(),
    created_by       UUID,
    updated_by       UUID,
    CONSTRAINT uq_products_sku UNIQUE (sku),
    CONSTRAINT ck_products_cost CHECK (standard_cost >= 0),
    CONSTRAINT ck_products_sale_price CHECK (sale_price >= 0),
    CONSTRAINT ck_products_min_stock CHECK (min_stock_level >= 0)
);

CREATE INDEX idx_products_category ON products (category_id);
CREATE INDEX idx_products_name ON products (lower(name));

CREATE TABLE customers (
    id                  UUID           PRIMARY KEY,
    code                VARCHAR(32)    NOT NULL,
    name                VARCHAR(255)   NOT NULL,
    tax_code            VARCHAR(64),
    email               VARCHAR(255),
    phone               VARCHAR(32),
    address             VARCHAR(255),
    payment_terms_days  INTEGER        NOT NULL DEFAULT 30,
    credit_limit        NUMERIC(19, 4) NOT NULL DEFAULT 0,
    is_active           BOOLEAN        NOT NULL DEFAULT TRUE,
    version             BIGINT         NOT NULL DEFAULT 0,
    created_at          TIMESTAMPTZ    NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ    NOT NULL DEFAULT now(),
    created_by          UUID,
    updated_by          UUID,
    CONSTRAINT uq_customers_code UNIQUE (code),
    CONSTRAINT ck_customers_credit_limit CHECK (credit_limit >= 0),
    CONSTRAINT ck_customers_payment_terms CHECK (payment_terms_days >= 0 AND payment_terms_days <= 365)
);

CREATE TABLE suppliers (
    id                  UUID         PRIMARY KEY,
    code                VARCHAR(32)  NOT NULL,
    name                VARCHAR(255) NOT NULL,
    tax_code            VARCHAR(64),
    email               VARCHAR(255),
    phone               VARCHAR(32),
    address             VARCHAR(255),
    payment_terms_days  INTEGER      NOT NULL DEFAULT 30,
    is_active           BOOLEAN      NOT NULL DEFAULT TRUE,
    version             BIGINT       NOT NULL DEFAULT 0,
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ  NOT NULL DEFAULT now(),
    created_by          UUID,
    updated_by          UUID,
    CONSTRAINT uq_suppliers_code UNIQUE (code),
    CONSTRAINT ck_suppliers_payment_terms CHECK (payment_terms_days >= 0 AND payment_terms_days <= 365)
);
