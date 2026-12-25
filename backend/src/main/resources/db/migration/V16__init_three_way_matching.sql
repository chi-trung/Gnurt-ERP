-- V16: 3-Way Matching Engine (PO vs GRN vs Supplier Bill) - issue #101
-- docs/design/issue-101-three-way-matching.md

ALTER TABLE company_settings
    ADD COLUMN three_way_price_tolerance_pct NUMERIC(7, 4) NOT NULL DEFAULT 2.0000;

ALTER TABLE supplier_bills
    ADD COLUMN match_status VARCHAR(24) NOT NULL DEFAULT 'UNMATCHED';

ALTER TABLE supplier_bills
    ADD COLUMN match_override_reason TEXT;

ALTER TABLE supplier_bills
    ADD COLUMN match_override_by UUID;

ALTER TABLE supplier_bills
    ADD COLUMN match_override_at TIMESTAMPTZ;

ALTER TABLE supplier_bills
    ADD CONSTRAINT ck_supplier_bills_match_status CHECK (match_status IN
        ('MATCHED', 'QTY_VARIANCE', 'PRICE_VARIANCE', 'BOTH_VARIANCE', 'OVERRIDDEN', 'UNMATCHED'));
