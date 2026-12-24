-- V13: HRM core (employees, attendance records, leave requests) — docs/03-database-erd.md V7, issue #15
-- Payroll tables are added in V14__init_hrm_payroll.sql.

CREATE TABLE employees (
    id              UUID           PRIMARY KEY,
    employee_code   VARCHAR(32)    NOT NULL,
    user_id         UUID REFERENCES users (id),
    full_name       VARCHAR(128)   NOT NULL,
    email           VARCHAR(255)   NOT NULL,
    phone           VARCHAR(32),
    department_id   UUID REFERENCES departments (id),
    branch_id       UUID REFERENCES branches (id),
    position_title  VARCHAR(128),
    hire_date       DATE,
    base_salary     NUMERIC(19, 4) NOT NULL DEFAULT 0,
    status          VARCHAR(16)    NOT NULL DEFAULT 'ACTIVE',
    version         BIGINT         NOT NULL DEFAULT 0,
    created_at      TIMESTAMPTZ    NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ    NOT NULL DEFAULT now(),
    created_by      UUID,
    updated_by      UUID,
    CONSTRAINT uq_employees_code UNIQUE (employee_code),
    CONSTRAINT uq_employees_email UNIQUE (email),
    CONSTRAINT ck_employees_status CHECK (status IN ('ACTIVE', 'INACTIVE', 'TERMINATED')),
    CONSTRAINT ck_employees_base_salary CHECK (base_salary >= 0)
);

CREATE TABLE attendance_records (
    id           UUID         PRIMARY KEY,
    employee_id  UUID         NOT NULL REFERENCES employees (id) ON DELETE CASCADE,
    work_date    DATE         NOT NULL,
    check_in     TIMESTAMPTZ,
    check_out    TIMESTAMPTZ,
    status       VARCHAR(16)  NOT NULL,
    notes        VARCHAR(255),
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    created_by   UUID,
    updated_by   UUID,
    CONSTRAINT uq_attendance_employee_date UNIQUE (employee_id, work_date),
    CONSTRAINT ck_attendance_status CHECK (status IN ('PRESENT', 'LATE', 'ABSENT', 'LEAVE'))
);

CREATE TABLE leave_requests (
    id           UUID         PRIMARY KEY,
    employee_id  UUID         NOT NULL REFERENCES employees (id) ON DELETE CASCADE,
    leave_type   VARCHAR(16)  NOT NULL,
    start_date   DATE         NOT NULL,
    end_date     DATE         NOT NULL,
    total_days   NUMERIC(5, 2) NOT NULL DEFAULT 0,
    reason       VARCHAR(255),
    status       VARCHAR(16)  NOT NULL DEFAULT 'PENDING',
    approved_by  UUID,
    approved_at  TIMESTAMPTZ,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    created_by   UUID,
    updated_by   UUID,
    CONSTRAINT ck_leave_type CHECK (leave_type IN ('ANNUAL', 'SICK', 'UNPAID')),
    CONSTRAINT ck_leave_status CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED', 'CANCELLED')),
    CONSTRAINT ck_leave_date_range CHECK (end_date >= start_date)
);

CREATE INDEX idx_attendance_employee_date ON attendance_records (employee_id, work_date);
CREATE INDEX idx_leave_employee_status ON leave_requests (employee_id, status);
