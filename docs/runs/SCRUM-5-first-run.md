# SCRUM-5 — First run smoke check

**Date:** 2026-12-25
**Runner:** Implementer (`.opencode/a-run/INSTRUCTIONS.md`, Ep 9 step 3)
**Stack:** PostgreSQL 17 (`docker compose up -d`), Spring Boot via `mvn spring-boot:run`, local HS256 test JWTs (`roles` claim: `EMPLOYEE`, `HR`)

## Start-up

- Docker daemon: running (Colima). No pre-existing `leavedesk-postgres-data` volume.
- Postgres health: `healthy`.
- Application start: `Started LeaveDeskApplication` — first start in **1.355 seconds** (process running for 1.455 s; 2026-12-25T16:10:51.735+05:30). After the fix below, re-verified start in **1.082 seconds** (process running for 1.162 s; 2026-12-25T16:12:24.501+05:30). Tomcat listened on port 8080.
- No startup errors in the log.

## Flyway migrations applied

| Version | Description | Result |
|---|---|---|
| V1 | `create leave type` | Applied |
| V2 | `seed default leave types` | Applied |

`Successfully applied 2 migrations to schema "public", now at version v2`. Seed rows: active `CASUAL`, `SICK`, `EARNED`.

## API calls

| # | Call | Expected | Actual | Pass / fail |
|---|---|---|---|---|
| 1 | `GET /api/v1/leave-types`, no token (`curl -i`) | 401 RFC 7807 with `WWW-Authenticate: Bearer` | 401 `application/problem+json` (`Authentication required`), `WWW-Authenticate: Bearer` | Pass |
| 2 | `GET /api/v1/leave-types`, EMPLOYEE | 200 with seeded active `CASUAL`, `EARNED`, `SICK` | 200 with all three seeded types, `active: true` | Pass |
| 3 | `POST {"code":"STUDY","name":"Study leave"}`, EMPLOYEE | 403 RFC 7807, no creation | 403 `application/problem+json` (`Access denied`) | Pass |
| 4 | Same POST, HR | 201 Created with body (`code: STUDY`, `active: true`) | 201 with generated id, `code: STUDY`, `name: Study leave`, `active: true` | Pass |
| 5 | Same POST again, HR | 409 RFC 7807 duplicate code | 409 `application/problem+json` (`Leave type code already exists`) | Pass |
| 6 | POST with `{"code":"study leave","name":"Study leave"}`, HR | 400 RFC 7807 invalid code format | 400 `application/problem+json` (`Request validation failed`) | Pass |
| 7 | `PUT` on STUDY: `{"name":"Exam leave","active":false}`, HR | 200 with `code: STUDY`, `name: Exam leave`, `active: false` | 200 with `code: STUDY`, `name: Exam leave`, `active: false` | Pass |
| 8 | `PUT` on STUDY with `{"code":"EXAM","name":"Exam leave","active":false}`, HR | 400 RFC 7807 immutable code | 400 `application/problem+json` (`Leave type code cannot be changed`) | Pass |
| 9 | `PUT` on random UUID `9f1c2c0e-6a4d-4b7a-9c2f-1e3b5d7a9f01`, HR | 404 RFC 7807 unknown ID | 404 `application/problem+json` (`Leave type not found`) | Pass |
| 10 | `DELETE` on STUDY, HR | 405 RFC 7807 (no delete operation; record remains) | 405 `application/problem+json` (`HTTP method not allowed`) | Pass |
| 11 | `GET /api/v1/leave-types`, HR | 200 with seeds plus STUDY as `Exam leave`, `active: false` | 200 with all three seeds plus STUDY `Exam leave`, `active: false` | Pass |

## Defect found and fixed

- **Call 1 initially failed the header check:** the 401 body/body status were correct, but `WWW-Authenticate: Bearer` was missing. `src/main/java/com/leavedesk/error/api/RestAuthenticationEntryPoint.java` called `response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer")` *after* `objectMapper.writeValue(response.getOutputStream(), ...)`, so the response was already committed and the header was dropped.
- **Fix (Task 6 code):** set `WWW-Authenticate: Bearer` before writing the problem-details body. Rebuilt/restarted from a clean database (fresh local volume created by this run) and re-ran all 11 calls; all passed, including the `WWW-Authenticate: Bearer` header.

## Clean-up

Application stopped, `docker compose down -v` removed this project's container/network/volume, and the temporary folder holding generated secrets and test tokens was deleted. No secrets or tokens are stored in this report.
