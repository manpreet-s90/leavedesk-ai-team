# ADR 0001: Modular monolith for v1

**Jira:** LD-1 — LeaveDesk MVP discovery
**Status:** Proposed, awaiting SDD approval

## Context

LeaveDesk v1 covers employee leave applications and balances, manager decisions,
and HR configuration for leave types, quotas, and holidays. The client describes
400 employees, asks for a simple system, accepts an API, and would like a first
version in about two months. Team size and operational capacity are unknown.

## Decision

Build one Spring Boot application as a modular monolith. Organize business
responsibilities into modules and deploy them as one application against one
PostgreSQL database.

## Consequences

- The MVP has one deployable unit and avoids distributed transactions and
  additional service operations.
- Module boundaries keep leave requests, balances/quotas, leave types, holidays,
  and minimal identity-mapping responsibilities explicit. Employee provisioning
  and manager-assignment data come from an external source/process to be agreed;
  no employee-administration capability is implied for v1.
- Modules share process and database availability; the design does not provide
  independent scaling or deployment.
- Revisit service separation only if confirmed future requirements demonstrate
  a need; it is not part of v1.
