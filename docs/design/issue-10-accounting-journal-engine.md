# Backend Design — Issue #10: Accounting Fiscal Periods & Double-Entry Engine

- **Issue:** #10
- **Ref:** `docs/02-business-flows.md#28`, `#3`, `docs/03-database-erd.md#v6`

## 1. Public Facade (`api/AccountingFacade.java`)
- Called synchronously inside the caller's `@Transactional` boundary for `GRN`, `Bill`, `DO`, `Invoice`, `SalesReturn`, `StockAdjustment`, `Payment`, and `PayrollRun`.
- **Acyclic rule:** `accounting` stores only `(source_type, source_id, source_no)`.

## 2. Hard Invariants
- Every `JournalEntry` MUST have `>= 2` lines, each side `>= 0` (exactly one of `debit`/`credit` `> 0`), and `SUM(debit) == SUM(credit)` (otherwise throw `UNBALANCED_JOURNAL_ENTRY`).
- Posting date inside a `CLOSED` `fiscal_period` throws `FISCAL_PERIOD_CLOSED` (`400`).
- Posted entries are immutable — `reverse(entryId, reason)` creates a NEW opposite `POSTED` entry and marks `reversed_by_id`.
