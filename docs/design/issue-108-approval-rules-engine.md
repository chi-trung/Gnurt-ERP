# Design — Configurable Multi-Level Approval Rules Engine (`#108`)

- **Issue:** `#108`
- **Module:** `identity` / `shared` (`modules/approvals`)
- **Migration:** `V17__init_approval_rules.sql`

## 1. Purpose & Governance
Replace hardcoded single-step approvals with configurable multi-level approval chains driven by document type and amount thresholds (e.g., PO `< 20M VND` → `PURCHASING` manager, `20M–100M` → `DIRECTOR`, `> 100M` → `DIRECTOR` + `ACCOUNTANT`).

## 2. Schema (`V17__init_approval_rules.sql`)
- `approval_rules` (`id`, `code` UNIQUE, `name`, `doc_type` [`PR`, `PO`, `SO`, `STOCK_ADJUSTMENT`, `LEAVE_REQUEST`], `min_amount NUMERIC(19,4) NOT NULL DEFAULT 0`, `max_amount NUMERIC(19,4)`, `is_active`, `priority INT`, audit cols)
- `approval_rule_steps` (`id`, `rule_id`, `step_order INT`, `required_role_code VARCHAR(40)`, `step_label VARCHAR(120)`)
- `approval_instances` (`id`, `doc_type`, `doc_id`, `doc_no`, `rule_id`, `current_step INT`, `total_steps INT`, `status` [`PENDING`, `APPROVED`, `REJECTED`], `created_at`, `updated_at`)
- `approval_instance_steps` (`id`, `instance_id`, `step_order INT`, `required_role_code`, `status` [`WAITING`, `PENDING`, `APPROVED`, `REJECTED`], `acted_by UUID`, `acted_at TIMESTAMPTZ`, `reason TEXT`)

## 3. API Endpoints
- `GET /api/v1/approvals/rules` / `POST /api/v1/approvals/rules` / `PUT /api/v1/approvals/rules/{id}` (`identity:role:manage`)
- `GET /api/v1/approvals/instances?docType=...&docId=...` (authenticated) — returns full step timeline for any document.
- `POST /api/v1/approvals/instances/initiate` (`ApprovalEngineFacade` synchronous internal call when submitting PR/PO/SO/Adj/Leave).
- `POST /api/v1/approvals/instances/{id}/act` (`{ action: 'APPROVE' | 'REJECT', reason?: string }`) — enforces user holds `required_role_code` (or `ADMIN`), advances to next step, or completes approval.
- Seed 5 sensible default rules in `V17__init_approval_rules.sql` so multi-level chains work out of the box!
