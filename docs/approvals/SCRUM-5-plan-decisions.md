# SCRUM-5 plan decisions human approval

- **Date:** 2026-12-24
- **Approver:** Mannu (human approver)

## Decisions

- **Default `active` and `code` rules:** New leave types are active by default; `code` must be upper-case letters and underscores only, and is unique ignoring case.
- **List endpoint:** `GET /api/v1/leave-types` returns all leave types, each with its `active` flag.
- **JWT:** Use test tokens for now; roles come from a `roles` claim; local test signing key only, never committed as a real secret. The real issuer is decided later.
