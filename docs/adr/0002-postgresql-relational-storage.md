# ADR 0002: PostgreSQL relational storage

**Jira:** LD-1 — LeaveDesk MVP discovery
**Status:** Proposed, awaiting SDD approval

## Context

The design needs related employee, leave type, quota, holiday, and request
records, with transactional validation to prevent concurrent submissions from
making available leave negative. The active Java/Spring stack profile specifies
Spring Data JPA, PostgreSQL, and Flyway.

## Decision

Use PostgreSQL as the application's relational database, Spring Data JPA for
persistence, and Flyway for versioned schema migrations.

## Consequences

- Foreign keys and unique constraints can protect employee, quota, type, and
  holiday relationships.
- Availability checks and related changes must be transactional and preserve
  the non-negative-balance invariant under concurrent requests. The simplest
  correct enforcement mechanism (such as an atomic update, constraint, or row
  lock) is selected during implementation.
- Schema evolution is explicit and versioned with Flyway.
- PostgreSQL becomes a runtime dependency; backup, recovery, and hosting
  requirements remain deployment decisions not defined by the PDD.
