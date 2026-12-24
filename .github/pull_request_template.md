**Definition of Done**
* [ ] Feature works as expected and passes manual testing
* [ ] Code follows project conventions and is lint-free
* [ ] Unit and integration tests are written and passing
* [ ] No sensitive data or hardcoded secrets
* [ ] Feature is documented (README, API docs / `docs/04-api-conventions.md`)
* [ ] CI/CD pipeline passes successfully
* [ ] Code is reviewed and approved
---
**Review Checklist**
* [ ] PR is linked to a GitHub Issue (`Closes #<issue-number>`)
* [ ] PR title follows naming convention (`[Feature]`, `[Fix]`, `[Refactor]`, `[Docs]`, `[Test]`, `[Chore]`, `[Build]`)
* [ ] Code is modular and follows SOLID / Modular Monolith boundaries (no cross-module Entity/Repo imports)
* [ ] Proper error handling and edge case coverage (`BigDecimal`, no negative stock, confirmation dialogs)
* [ ] API responses are consistent and documented
* [ ] Git history is clean (no debug commits, Conventional Commits with `(#<issue-number>)`)
* [ ] No unused code, commented-out blocks, or console logs
* [ ] Feature is integrated and does not break existing flows / layout (`1024px`, `1280px`, `1440px`, `1920px`)
---
**Test Coverage**
* Unit / Integration Tests: `<command> -> <pass/fail summary>`
* Manual Test Results: `<endpoints tested / UI viewport checks / confirmations & bulk actions checked>`
---
**Change Description**
* Design: `<docs link or N/A>`
* Summarize changes clearly (grouped by commit/scope if multiple).
---
**Related Tasks / Issues**
* Closes #<issue-number>
