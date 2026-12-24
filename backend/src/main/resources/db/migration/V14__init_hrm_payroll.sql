-- V14: payroll runs and lines — docs/03-database-erd.md V7, issue #35
-- V13__init_hrm.sql owns employees, attendance_records and leave_requests.

CREATE TABLE payroll_runs (
    id                UUID           PRIMARY KEY,
    payroll_no        VARCHAR(64)    NOT NULL,
    period_month      VARCHAR(7)     NOT NULL,
    status            VARCHAR(16)    NOT NULL DEFAULT 'DRAFT',
    total_gross       NUMERIC(19, 4) NOT NULL DEFAULT 0,
    total_deduction   NUMERIC(19, 4) NOT NULL DEFAULT 0,
    total_net         NUMERIC(19, 4) NOT NULL DEFAULT 0,
    journal_entry_id  UUID,
    approved_by       UUID,
    paid_at           TIMESTAMPTZ,
    version           BIGINT         NOT NULL DEFAULT 0,
    created_at        TIMESTAMPTZ    NOT NULL DEFAULT now(),
    updated_at        TIMESTAMPTZ    NOT NULL DEFAULT now(),
    created_by        UUID,
    updated_by        UUID,
    CONSTRAINT uq_payroll_runs_no UNIQUE (payroll_no),
    CONSTRAINT uq_payroll_runs_period UNIQUE (period_month),
    CONSTRAINT ck_payroll_runs_status CHECK (status IN ('DRAFT', 'APPROVED', 'POSTED', 'PAID'))
);

CREATE TABLE payroll_lines (
    id                UUID           PRIMARY KEY,
    payroll_run_id    UUID           NOT NULL REFERENCES payroll_runs (id) ON DELETE CASCADE,
    employee_id       UUID           NOT NULL REFERENCES employees (id),
    base_salary       NUMERIC(19, 4) NOT NULL DEFAULT 0,
    working_days      NUMERIC(5, 2)  NOT NULL DEFAULT 0,
    unpaid_leave_days NUMERIC(5, 2)  NOT NULL DEFAULT 0,
    allowance_amount  NUMERIC(19, 4) NOT NULL DEFAULT 0,
    deduction_amount  NUMERIC(19, 4) NOT NULL DEFAULT 0,
    net_salary        NUMERIC(19, 4) NOT NULL DEFAULT 0,
    CONSTRAINT uq_payroll_lines_employee UNIQUE (payroll_run_id, employee_id)
);

CREATE INDEX idx_payroll_lines_run ON payroll_lines (payroll_run_id);

-- Deductions withheld from employees (BHXH/BHYT/BHTN + PIT) and employer contributions are
-- remitted through a dedicated liability account (the seeded CoA has no insurance account).
INSERT INTO accounts (id, code, name, account_type, normal_balance, parent_id, is_postable, is_active,
                      created_at, updated_at)
VALUES (gen_random_uuid(), '2220', 'Insurance & PIT Payable', 'LIABILITY', 'CREDIT', NULL, TRUE, TRUE,
        now(), now())
ON CONFLICT (code) DO NOTHING;
