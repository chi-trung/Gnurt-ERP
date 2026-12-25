-- V17: Configurable Multi-Level Approval Rules Engine - issue #108
-- docs/design/issue-108-approval-rules-engine.md

CREATE TABLE approval_rules (
    id          UUID           PRIMARY KEY,
    code        VARCHAR(64)    NOT NULL,
    name        VARCHAR(160)   NOT NULL,
    doc_type    VARCHAR(24)    NOT NULL,
    min_amount  NUMERIC(19, 4) NOT NULL DEFAULT 0,
    max_amount  NUMERIC(19, 4),
    is_active   BOOLEAN        NOT NULL DEFAULT TRUE,
    priority    INTEGER        NOT NULL DEFAULT 10,
    created_at  TIMESTAMPTZ    NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ    NOT NULL DEFAULT now(),
    created_by  UUID,
    updated_by  UUID,
    CONSTRAINT uq_approval_rules_code UNIQUE (code),
    CONSTRAINT ck_approval_rules_doc_type CHECK (doc_type IN
        ('PR', 'PO', 'SO', 'STOCK_ADJUSTMENT', 'LEAVE_REQUEST')),
    CONSTRAINT ck_approval_rules_amount_range CHECK (max_amount IS NULL OR max_amount >= min_amount)
);

CREATE TABLE approval_rule_steps (
    id                 UUID         PRIMARY KEY,
    rule_id            UUID         NOT NULL REFERENCES approval_rules (id) ON DELETE CASCADE,
    step_order         INTEGER      NOT NULL,
    required_role_code VARCHAR(40)  NOT NULL,
    step_label         VARCHAR(120) NOT NULL,
    CONSTRAINT uq_approval_rule_steps_rule_order UNIQUE (rule_id, step_order),
    CONSTRAINT ck_approval_rule_steps_order CHECK (step_order > 0)
);

CREATE INDEX idx_approval_rule_steps_rule ON approval_rule_steps (rule_id);

CREATE TABLE approval_instances (
    id           UUID         PRIMARY KEY,
    doc_type     VARCHAR(24)  NOT NULL,
    doc_id       UUID         NOT NULL,
    doc_no       VARCHAR(64)  NOT NULL,
    rule_id      UUID REFERENCES approval_rules (id),
    current_step INTEGER      NOT NULL DEFAULT 1,
    total_steps  INTEGER      NOT NULL DEFAULT 1,
    status       VARCHAR(16)  NOT NULL DEFAULT 'PENDING',
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    created_by   UUID,
    updated_by   UUID,
    CONSTRAINT ck_approval_instances_status CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED')),
    CONSTRAINT ck_approval_instances_doc_type CHECK (doc_type IN
        ('PR', 'PO', 'SO', 'STOCK_ADJUSTMENT', 'LEAVE_REQUEST'))
);

CREATE INDEX idx_approval_instances_doc ON approval_instances (doc_type, doc_id);
CREATE INDEX idx_approval_instances_status ON approval_instances (status);

CREATE TABLE approval_instance_steps (
    id                 UUID        PRIMARY KEY,
    instance_id        UUID        NOT NULL REFERENCES approval_instances (id) ON DELETE CASCADE,
    step_order         INTEGER     NOT NULL,
    required_role_code VARCHAR(40) NOT NULL,
    step_label         VARCHAR(120),
    status             VARCHAR(16) NOT NULL DEFAULT 'WAITING',
    acted_by           UUID,
    acted_at           TIMESTAMPTZ,
    reason             TEXT,
    CONSTRAINT ck_approval_instance_steps_status CHECK (status IN ('WAITING', 'PENDING', 'APPROVED', 'REJECTED')),
    CONSTRAINT ck_approval_instance_steps_order CHECK (step_order > 0)
);

CREATE INDEX idx_approval_instance_steps_instance ON approval_instance_steps (instance_id);

-- 5 default rules so multi-level chains work out of the box
INSERT INTO approval_rules (id, code, name, doc_type, min_amount, max_amount, is_active, priority) VALUES
    ('a1000000-0000-4000-8000-000000000001', 'PO_LOW', 'PO under 20M - Purchasing Manager',
     'PO', 0, 20000000, TRUE, 10),
    ('a1000000-0000-4000-8000-000000000002', 'PO_MID', 'PO 20M to 100M - Director',
     'PO', 20000000, 100000000, TRUE, 20),
    ('a1000000-0000-4000-8000-000000000003', 'PO_HIGH', 'PO over 100M - Director + Chief Accountant',
     'PO', 100000000, NULL, TRUE, 30),
    ('a1000000-0000-4000-8000-000000000004', 'SO_STD', 'Standard sales order - Director',
     'SO', 0, NULL, TRUE, 10),
    ('a1000000-0000-4000-8000-000000000005', 'PR_STD', 'Standard purchase requisition - Purchasing Manager',
     'PR', 0, NULL, TRUE, 10);

INSERT INTO approval_rule_steps (id, rule_id, step_order, required_role_code, step_label) VALUES
    ('b1000000-0000-4000-8000-000000000001', 'a1000000-0000-4000-8000-000000000001', 1, 'PURCHASING',
     'Purchasing Manager Approval'),
    ('b1000000-0000-4000-8000-000000000002', 'a1000000-0000-4000-8000-000000000002', 1, 'DIRECTOR',
     'Director Approval'),
    ('b1000000-0000-4000-8000-000000000003', 'a1000000-0000-4000-8000-000000000003', 1, 'DIRECTOR',
     'Director Approval'),
    ('b1000000-0000-4000-8000-000000000004', 'a1000000-0000-4000-8000-000000000003', 2, 'ACCOUNTANT',
     'Chief Accountant Review'),
    ('b1000000-0000-4000-8000-000000000005', 'a1000000-0000-4000-8000-000000000004', 1, 'DIRECTOR',
     'Director Approval'),
    ('b1000000-0000-4000-8000-000000000006', 'a1000000-0000-4000-8000-000000000005', 1, 'PURCHASING',
     'Purchasing Manager Approval');
