-- V23: Departmental Budget Control & Variance Alerts - issue #107
-- docs/design/issue-107-departmental-budgets.md

CREATE TABLE department_budgets (
    id                    UUID           PRIMARY KEY,
    fiscal_period_id      UUID           NOT NULL REFERENCES fiscal_periods (id),
    department_id         UUID           NOT NULL REFERENCES departments (id),
    account_id            UUID           NOT NULL REFERENCES accounts (id),
    budget_amount         NUMERIC(19, 4) NOT NULL,
    warning_threshold_pct NUMERIC(7, 4)  NOT NULL DEFAULT 90.0000,
    notes                 VARCHAR(255),
    version               BIGINT         NOT NULL DEFAULT 0,
    created_at            TIMESTAMPTZ    NOT NULL DEFAULT now(),
    updated_at            TIMESTAMPTZ    NOT NULL DEFAULT now(),
    created_by            UUID,
    updated_by            UUID,
    CONSTRAINT uq_department_budgets_scope UNIQUE (fiscal_period_id, department_id, account_id),
    CONSTRAINT ck_department_budgets_amount CHECK (budget_amount >= 0),
    CONSTRAINT ck_department_budgets_threshold CHECK (warning_threshold_pct >= 0 AND warning_threshold_pct <= 100)
);

CREATE INDEX idx_department_budgets_period ON department_budgets (fiscal_period_id);
CREATE INDEX idx_department_budgets_department ON department_budgets (department_id);
