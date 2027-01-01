# SCRUM-5 refinement human approval

- **Date:** 2026-12-24
- **Approver:** Mannu (human approver)

## Decisions

- **Scope:** Remove refined ACs 9–11 from SCRUM-5 (endpoints owned by SCRUM-7, SCRUM-8, SCRUM-9, SCRUM-10) and record the rules as comments on those stories.
- **Status codes:** Every error returns RFC 7807 problem details; validation errors → `400 Bad Request`, unknown `leaveTypeId` → `404 Not Found`, not authenticated → `401 Unauthorized`, authenticated but wrong role → `403 Forbidden`, duplicate code stays `409 Conflict`.
- **Commit key:** Change the commit format in `profiles/java-spring.md` to `SCRUM-<n>: <imperative summary>` (example `SCRUM-5: Add leave type API`).

## Clarification (2026-12-27)

The ACs 9–11 in the Scope decision above are the numbers from before this decision was applied. After they were removed, the list was renumbered. Today's ACs 9–11 are other criteria and belong to SCRUM-5.
