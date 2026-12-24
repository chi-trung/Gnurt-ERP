-- V3: master data core (company settings, warehouses, categories, uoms, taxes, chart of accounts)
-- V1 = document_sequences (shared core), V2 = identity (branches, departments, users, roles, ...).
-- Products, customers and suppliers land in V4__init_masterdata_partners.sql.

CREATE TABLE company_settings (
    id             UUID         PRIMARY KEY,
    company_name   VARCHAR(255) NOT NULL,
    tax_code       VARCHAR(64),
    base_currency  VARCHAR(8)   NOT NULL DEFAULT 'VND',
    address        VARCHAR(255),
    email          VARCHAR(255),
    phone          VARCHAR(64),
    logo_url       VARCHAR(512),
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    created_by     UUID,
    updated_by     UUID
);

CREATE TABLE warehouses (
    id          UUID         PRIMARY KEY,
    branch_id   UUID         NOT NULL REFERENCES branches (id),
    code        VARCHAR(32)  NOT NULL,
    name        VARCHAR(128) NOT NULL,
    address     VARCHAR(255),
    is_active   BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    created_by  UUID,
    updated_by  UUID,
    CONSTRAINT uq_warehouses_code UNIQUE (code)
);

CREATE INDEX idx_warehouses_branch ON warehouses (branch_id);

CREATE TABLE categories (
    id          UUID         PRIMARY KEY,
    parent_id   UUID REFERENCES categories (id),
    code        VARCHAR(32)  NOT NULL,
    name        VARCHAR(128) NOT NULL,
    is_active   BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    created_by  UUID,
    updated_by  UUID,
    CONSTRAINT uq_categories_code UNIQUE (code)
);

CREATE TABLE uoms (
    id          UUID         PRIMARY KEY,
    code        VARCHAR(32)  NOT NULL,
    name        VARCHAR(128) NOT NULL,
    is_active   BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    created_by  UUID,
    updated_by  UUID,
    CONSTRAINT uq_uoms_code UNIQUE (code)
);

CREATE TABLE taxes (
    id          UUID          PRIMARY KEY,
    code        VARCHAR(32)   NOT NULL,
    name        VARCHAR(128)  NOT NULL,
    rate        NUMERIC(7, 4) NOT NULL DEFAULT 0,
    is_default  BOOLEAN       NOT NULL DEFAULT FALSE,
    is_active   BOOLEAN       NOT NULL DEFAULT TRUE,
    created_at  TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ   NOT NULL DEFAULT now(),
    created_by  UUID,
    updated_by  UUID,
    CONSTRAINT uq_taxes_code UNIQUE (code),
    CONSTRAINT ck_taxes_rate_range CHECK (rate >= 0 AND rate <= 100)
);

CREATE TABLE accounts (
    id              UUID         PRIMARY KEY,
    code            VARCHAR(32)  NOT NULL,
    name            VARCHAR(128) NOT NULL,
    account_type    VARCHAR(16)  NOT NULL,
    normal_balance  VARCHAR(8)   NOT NULL,
    parent_id       UUID REFERENCES accounts (id),
    is_postable     BOOLEAN      NOT NULL DEFAULT TRUE,
    is_active       BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    created_by      UUID,
    updated_by      UUID,
    CONSTRAINT uq_accounts_code UNIQUE (code),
    CONSTRAINT ck_accounts_type CHECK (account_type IN ('ASSET', 'LIABILITY', 'EQUITY', 'REVENUE', 'EXPENSE')),
    CONSTRAINT ck_accounts_normal_balance CHECK (normal_balance IN ('DEBIT', 'CREDIT'))
);
