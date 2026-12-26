# ADR 0003: REST API with JWT role authorization

**Jira:** LD-1 — LeaveDesk MVP discovery
**Status:** Proposed, awaiting SDD approval

## Context

The client says an API is sufficient for v1 and does not require a web UI. The
PDD identifies employee, manager, and HR roles. The active stack profile
specifies Spring Security with JWT roles `EMPLOYEE`, `MANAGER`, and `HR`.

## Decision

Expose the v1 capabilities through a versioned JSON REST API under `/api/v1`.
Use Spring Security to authenticate JWTs and enforce the three role
authorizations. Resolve employee identity from the authenticated subject rather
than a caller-supplied identity for self-service requests.

## Consequences

- API clients can use the required workflows without a v1 web UI.
- Role checks and manager-to-request ownership checks are part of the API
  boundary and service authorization.
- The JWT issuer, login flow, claim format, key management, and employee
  provisioning source must be agreed before implementation; this decision does
  not select an identity provider.
- A future UI can consume the API without being included in this MVP decision.
