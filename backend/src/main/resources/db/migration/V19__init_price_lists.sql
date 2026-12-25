-- V19: B2B Price Lists & Volume Discounts - issue #103
-- docs/design/issue-103-b2b-price-lists.md

ALTER TABLE customers
    ADD COLUMN price_tier VARCHAR(24) NOT NULL DEFAULT 'RETAIL';

ALTER TABLE customers
    ADD CONSTRAINT ck_customers_price_tier CHECK (price_tier IN ('RETAIL', 'WHOLESALE', 'VIP'));

CREATE TABLE price_lists (
    id             UUID         PRIMARY KEY,
    code           VARCHAR(32)  NOT NULL,
    name           VARCHAR(128) NOT NULL,
    tier           VARCHAR(24)  NOT NULL,
    currency       VARCHAR(8)   NOT NULL DEFAULT 'VND',
    effective_from DATE         NOT NULL,
    effective_to   DATE,
    is_active      BOOLEAN      NOT NULL DEFAULT TRUE,
    version        BIGINT       NOT NULL DEFAULT 0,
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    created_by     UUID,
    updated_by     UUID,
    CONSTRAINT uq_price_lists_code UNIQUE (code),
    CONSTRAINT ck_price_lists_tier CHECK (tier IN ('RETAIL', 'WHOLESALE', 'VIP')),
    CONSTRAINT ck_price_lists_window CHECK (effective_to IS NULL OR effective_to >= effective_from)
);

CREATE INDEX idx_price_lists_tier_active ON price_lists (tier, is_active);

CREATE TABLE price_list_rules (
    id            UUID           PRIMARY KEY,
    price_list_id UUID           NOT NULL REFERENCES price_lists (id) ON DELETE CASCADE,
    product_id    UUID           NOT NULL REFERENCES products (id),
    min_qty       NUMERIC(19, 4) NOT NULL DEFAULT 1,
    unit_price    NUMERIC(19, 4) NOT NULL,
    discount_rate NUMERIC(7, 4)  NOT NULL DEFAULT 0,
    notes         VARCHAR(255),
    CONSTRAINT ck_price_list_rules_min_qty CHECK (min_qty > 0),
    CONSTRAINT ck_price_list_rules_unit_price CHECK (unit_price >= 0),
    CONSTRAINT ck_price_list_rules_discount CHECK (discount_rate >= 0 AND discount_rate <= 100),
    CONSTRAINT uq_price_list_rules_product_min_qty UNIQUE (price_list_id, product_id, min_qty)
);

CREATE INDEX idx_price_list_rules_product ON price_list_rules (product_id);
