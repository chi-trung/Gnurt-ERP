## Summary
Closes #

Briefly describe what changed and why.

## Type of Change
- [ ] `feat` (new feature)
- [ ] `fix` (bug fix)
- [ ] `refactor` (code restructure)
- [ ] `test` (tests only)
- [ ] `docs` / `chore` / `ci`

## Checklist
### Backend (if touched)
- [ ] Follows Modular Monolith boundaries (no cross-module Entity/Repository imports)
- [ ] Uses `BigDecimal` / `NUMERIC(19,4)` for money & quantities
- [ ] `@PreAuthorize` matches `docs/01-domain-overview.md`
- [ ] New Flyway migration added (no edits to existing applied migrations)
- [ ] `./mvnw test` passes

### Frontend (if touched)
- [ ] Follows mature enterprise design rules (no rounded pill slop, hairline borders, tabular numerals)
- [ ] Destructive/critical actions have confirmation dialog (+ reason input where required)
- [ ] Bulk actions (if applicable) validate eligible rows & show selection count bar
- [ ] No broken layout / horizontal page overflow at `1280x720` and `1440x900`
- [ ] Typecheck & build pass

### Contract & Docs
- [ ] `docs/04-api-conventions.md` updated if any endpoint/DTO/error code changed
- [ ] No secrets, passwords, or JWT tokens logged or committed
