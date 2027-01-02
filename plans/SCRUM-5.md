# Implementation Plan — SCRUM-5: HR manages leave types

Status: Done — deployed locally (2027-01-01, Docker; see `docs/runs/SCRUM-5-deployment.md`)
Pull request: #1 — https://github.com/manpreet-s90/leavedesk-ai-team/pull/1

**Story:** SCRUM-5 (Jira, 11 refined acceptance criteria, updated 2026-12-24)
**Sources:** `AGENTS.md`, `profiles/java-spring.md`, `docs/sdd.md` (§3, §4, §5, §7, §8, §10, §11), `docs/adr/0001`–`0003`, `docs/stories/SCRUM-5-analysis.md`, `docs/approvals/SCRUM-5-refinement.md`, Jira `SCRUM-5` (read-only).

## Scope

- Minimum Java 21 / Spring Boot 3 / Maven project setup required to run the first story (nothing beyond it).
- PostgreSQL schema and Flyway bootstrap seed data for the `leave_type` table only: active `CASUAL`, `SICK`, `EARNED`.
- Leave Type module (`com.leavedesk.leavetype.{api,service,domain,repository}`): `GET /api/v1/leave-types`, `POST /api/v1/hr/leave-types`, `PUT /api/v1/hr/leave-types/{leaveTypeId}`; create, duplicate-code conflict, name/active update, immutable `code`, unknown-ID rejection, no delete operation.
- JWT role security (`EMPLOYEE`, `MANAGER`, `HR`) and global RFC 7807 problem-details error handling for 400, 401, 403, 404, 409.
- Unit, `@WebMvcTest`, and Testcontainers PostgreSQL tests; ≥80% service line coverage.

## Out of scope

- Deleting leave types or any `DELETE` leave-type endpoint; non-leave HR configuration.
- All other SDD modules/tables/endpoints (Employee, LeaveQuota, Holiday, LeaveRequest, balances, quota and holiday APIs), JWT issuer/login/provisioning implementation.
- Adding undocumented `code`/`name` format, length, or case-sensitivity rules; changes to Jira or commits in this planning step.

## Tasks

Each task is half a day or less. Packages follow `profiles/java-spring.md`: `com.leavedesk.<module>.{api,service,domain,repository}`; cross-cutting concerns use `com.leavedesk.security.api` and `com.leavedesk.error.api`.

1. ✅ **Minimum project setup** — Create `pom.xml` (Java 21, Spring Boot 3; `web`, `data-jpa`, `security`, `oauth2-resource-server`, `validation`, `flyway-core`, `flyway-database-postgresql`, PostgreSQL driver; `spring-boot-starter-test`, `spring-security-test`, Testcontainers PostgreSQL/JUnit 5, JaCoCo), `src/main/java/com/leavedesk/LeaveDeskApplication.java`, `src/main/resources/application.yml` (datasource/JPA/Flyway/JWT properties via environment variables, no secrets; local test-token verification only until the real issuer is decided), `docker-compose.yml` (single PostgreSQL service), `.gitignore`. No other modules or dependencies. *Serves: enables AC 1, 2, 5, 10, 11.*

2. ✅ **Flyway migration, seed data, entity and repository** — `src/main/resources/db/migration/V1__create_leave_type.sql` (`leave_type` with `id UUID PK`, `code VARCHAR NOT NULL`, `name VARCHAR NOT NULL`, `active BOOLEAN NOT NULL DEFAULT TRUE`, case-insensitive unique constraint/index on `UPPER(code)`), `V2__seed_default_leave_types.sql` (active `CASUAL`, `SICK`, `EARNED` with fixed UUIDs and `ON CONFLICT (code) DO NOTHING`), `com.leavedesk.leavetype.domain.LeaveType` (JPA entity; `code` never mutated after insert), `com.leavedesk.leavetype.repository.LeaveTypeRepository` (`findAllByOrderByCodeAsc`, `findByCodeIgnoreCase`, `existsByCodeIgnoreCase`, `findById`). *Serves: AC 1, 2, 4, 5, 8, 9.*

3. ✅ **DTOs and domain exceptions** — `com.leavedesk.leavetype.api.LeaveTypeCreateRequest` (`@NotBlank` + `@Pattern("^[A-Z_]+$")` `code` — upper-case letters and underscores only, `@NotBlank name`; optional `active` defaulting to `true`), `LeaveTypeUpdateRequest` (`@NotBlank name`, `@NotNull active`, optional `code` compared case-insensitively so an attempted code change is detectable), `LeaveTypeResponse` (`id`, `code`, `name`, `active`); `com.leavedesk.leavetype.domain` exceptions `DuplicateLeaveTypeCodeException`, `LeaveTypeCodeImmutableException`, `LeaveTypeNotFoundException`. No other format/length/case constraints beyond `@NotBlank`, `@NotNull`, and the decided `code` pattern. *Serves: AC 2, 3, 5, 6, 7, 8.*

4. ✅ **LeaveTypeService** — `com.leavedesk.leavetype.service.LeaveTypeService` (constructor injection, `@Transactional`): `list()` returns all configured types (active and inactive) ordered by code with their `active` flag (decided); `create()` rejects duplicate code ignoring case (409, including unique-constraint race), defaults `active` to `true` when omitted (decided), returns the created type; `update(UUID, LeaveTypeUpdateRequest)` loads by ID (404 if absent), rejects any `code` value differing case-insensitively from the stored code (400), updates `name`/`active` only; expose no delete method. *Serves: AC 1, 2, 4, 5, 6, 7, 8, 9.*

5. ✅ **LeaveTypeController** — `com.leavedesk.leavetype.api.LeaveTypeController`: `GET /api/v1/leave-types` → `200 OK` list; `POST /api/v1/hr/leave-types` → `201 Created` with body; `PUT /api/v1/hr/leave-types/{leaveTypeId}` → `200 OK`; no `DELETE` mapping. *Serves: AC 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11.*

6. ✅ **Global RFC 7807 error handling** — `com.leavedesk.error.api.GlobalExceptionHandler` (`@RestControllerAdvice`, `application/problem+json`): Bean Validation / unreadable body / invalid UUID path → `400 Bad Request`; immutable code → `400 Bad Request`; unknown `leaveTypeId` → `404 Not Found`; duplicate code ignoring case and unique-constraint violation → `409 Conflict`; unsupported HTTP method (including `DELETE` on leave-type paths) → `405 Method Not Allowed`. `com.leavedesk.security.api.RestAuthenticationEntryPoint` (401) and `RestAccessDeniedHandler` (403) so filter-chain denials also return RFC 7807 problem details. *Serves: AC 3, 4, 6, 7, 8, 9, 10, 11.*

7. ✅ **JWT security and role authorization** — `com.leavedesk.security.api.SecurityConfig` (stateless `SecurityFilterChain`, CSRF disabled, OAuth2/JWT resource server configured from environment properties for local test tokens with a local test signing key, real issuer decided later, JWT-claim-to-authority converter for `EMPLOYEE`, `MANAGER`, `HR`), `com.leavedesk.security.api.JwtRoleConverter` (maps the JWT `roles` claim to Spring authorities): permit `GET /api/v1/leave-types` to authenticated callers with any of the three roles, `/api/v1/hr/leave-types/**` to `HR` only, wire the 401/403 handlers from Task 6. *Serves: AC 1, 2, 5, 10, 11.*

8. ✅ **Service unit tests** — `src/test/java/com/leavedesk/leavetype/service/LeaveTypeServiceTest.java` (JUnit 5 + Mockito, constructor-injected mock repository): 9 named tests covering listing, create, default `active` when omitted, duplicate conflict ignoring case, non-duplicate integrity violation translation, user text mentioning the index name, name/active update, code immutability ignoring case, unknown ID. Also `src/test/java/com/leavedesk/security/api/JwtRoleConverterTest.java` (4 named tests) verifying the JWT `roles` claim maps to Spring authorities and only exact role names are accepted. *Serves: AC 1–8, 10, 11 (service/converter rules).*

9. ✅ **Controller and security `@WebMvcTest` tests** — `src/test/java/com/leavedesk/leavetype/api/LeaveTypeControllerTest.java` (16 named tests, including all-types-with-`active`-flag lookup, default `active` on create, upper-case/underscore `code` format, case-insensitive duplicate/code-change checks, `415`/`406` errors, framework `4xx` status preservation, logged unexpected/integrity errors, and no `Location` header on create) and `src/test/java/com/leavedesk/security/api/LeaveTypeSecurityMvcTest.java` (5 named tests, importing `SecurityConfig`, using `jwt()` post-processors with test tokens whose `roles` claim carries the role to exercise real filter-chain authentication/authorization and RFC 7807 error bodies). *Serves: AC 1–11.*

10. ✅ **Repository, service and real-HTTP Testcontainers tests** — `src/test/java/com/leavedesk/leavetype/repository/LeaveTypeRepositoryTest.java` (5 named tests) with PostgreSQL Testcontainer (`postgres:17-alpine`, same image as `docker-compose.yml`): verifies Flyway V1/V2 bootstrap seed with `active` flags, case-insensitive unique constraint, name/active persistence with unchanged code, unknown ID, and that migrations do not delete seeded records. Extra tests: `src/test/java/com/leavedesk/leavetype/service/LeaveTypeServiceIT.java` (1 named test) checks that a concurrent insert violating the unique index still maps to duplicate-code conflict with the database cause; `src/test/java/com/leavedesk/security/api/AuthenticationHeaderIT.java` (2 named tests) starts the full application on a random port with a PostgreSQL Testcontainer and a runtime-generated HS256 signing key, checks unauthenticated `GET /api/v1/leave-types` returns 401, `application/problem+json`, and `WWW-Authenticate: Bearer`, and checks a firewall-rejected path keeps its `400` instead of an error-dispatch `401`; `src/test/java/com/leavedesk/security/api/SignedTokenIT.java` (7 named tests) exercises real-HTTP signed tokens for all three roles reading, HR create/update, `EMPLOYEE`/`MANAGER` `403`, and wrong key, expired, wrong issuer and malformed tokens returning `401`. `maven-surefire-plugin` includes `**/*IT.java` so `mvn test` runs them. *Serves: AC 1, 2, 4, 5, 8, 9, 10, 11.*

11. ✅ **Coverage gate and verification pass** — Configure JaCoCo check in `pom.xml` bound to `verify` enforcing ≥80% line coverage for `com.leavedesk.leavetype.service` (all `*Service` classes); run `mvn verify`, `docker compose up -d`, and `mvn spring-boot:run` smoke check of `GET /api/v1/leave-types` with test-only JWTs whose `roles` claim carries `EMPLOYEE` and `HR`; fix any failures. *Serves: all ACs (verification).*
    - Verification before review (2026-12-26): `mvn clean verify` passed (31 tests, 0 failures). JaCoCo service gate passed; `LeaveTypeService` line coverage 100.0% (27/27).
    - Seven deliberate breaks exercised one at a time (src/main restored after each, confirmed by `diff -r`). Score: 4/7 caught before, 7/7 after (break 5 was missed before the new fallback-authentication test).
    - Added tests (small, behavior-focused):
      - `JwtRoleConverterTest.unknownRolesAreNotMappedToAuthorities` — unknown JWT role strings are ignored; only `EMPLOYEE`/`MANAGER`/`HR` map to authorities (closes break 6).
      - `LeaveTypeControllerTest.unexpectedFailureReturnsGeneric500ProblemWithoutLeakingDetails` — unexpected errors return RFC 7807 500 with generic detail, no exception-message leak (closes break 7).
      - `LeaveTypeSecurityMvcTest.unauthenticatedRequestToUnmatchedPathReturns401Problem` — unauthenticated request to a path no rule mentions gets 401 RFC 7807 (closes break 5).
    - No new test added for breaks 1/4: existing tests already catch them (indirectly for break 1 NPE-on-precheck path, and for break 4 via 500 side effect) and the asserted behavior contracts are already present; adding duplicates would not improve signal.
    - Evidence: `docs/runs/SCRUM-5-verification.md`.
    - Verification after review (2026-12-27): `mvn clean verify` passed (49 tests, 0 failures). JaCoCo service gate passed; `LeaveTypeService` line coverage 100.0% (34/34).

## Review fixes

- **Error handling and database errors (`d83678e`):** log unexpected and integrity errors with the exception and request context; translate only the `leave_type_code_upper_idx` constraint to duplicate-code `409` and keep the cause; return `415` for unsupported media types, `406` for unsupported `Accept`, and keep framework `4xx` statuses before the `500` fallback.
- **Roles, unlisted paths and moved handlers (`4ac50c1`):** accept only exact `EMPLOYEE`/`MANAGER`/`HR` role values; deny unlisted paths with `anyRequest().denyAll()`; permit internal `ERROR` dispatches so a firewall-rejected path keeps its `400`; move `RestAuthenticationEntryPoint` and `RestAccessDeniedHandler` to `com.leavedesk.security.api`.
- **`Location` header (`f8c5377`):** `POST /api/v1/hr/leave-types` returns `201 Created` with the body only; `LeaveTypeControllerTest.createLeaveTypeReturns201ForHr` asserts no `Location` header.
- **Real-HTTP signed-token tests (`4dea3a1`):** `SignedTokenIT` covers all three roles reading, HR create/update, `EMPLOYEE`/`MANAGER` `403`, and wrong key, expired, wrong issuer and malformed tokens returning `401`. The signing key is used as plain UTF-8 text, not decoded from Base64.
- `LeaveTypeControllerTest` holds both error-handling and `Location` tests, so the whole file is committed in `f8c5377`, the first commit where it is green.

## AC → task → test

| Refined AC | Tasks | Named test(s) |
|---|---|---|
| 1. Seeded active `CASUAL`, `SICK`, `EARNED` visible to all three roles via `GET /api/v1/leave-types`, unique codes, no duplicates | 1, 2, 4, 5, 7 | Unit: `LeaveTypeServiceTest.listReturnsConfiguredLeaveTypes`; `@WebMvcTest`: `LeaveTypeControllerTest.getLeaveTypesReturnsAllTypesWithActiveFlagForEmployeeManagerAndHr`; Testcontainers: `LeaveTypeRepositoryTest.flywayBootstrapSeedsActiveCasualSickAndEarnedWithoutDuplicates` |
| 2. HR creates leave type with unique code and name; code immutable; visible in lookups | 1, 2, 3, 4, 5, 7 | Unit: `LeaveTypeServiceTest.createSavesLeaveTypeWithUniqueCode`, `LeaveTypeServiceTest.createDefaultsActiveToTrueWhenOmitted`; `@WebMvcTest`: `LeaveTypeControllerTest.createLeaveTypeReturns201ForHr`, `LeaveTypeControllerTest.createWithOmittedActiveDefaultsToTrue`; Testcontainers: `LeaveTypeRepositoryTest.uniqueCodeConstraintRejectsDuplicateInsertIgnoringCase` |
| 3. HR create with missing `code`/`name` or invalid body → 400 RFC 7807, no creation | 3, 5, 6 | `@WebMvcTest`: `LeaveTypeControllerTest.createWithMissingOrInvalidBodyReturns400Problem`, `LeaveTypeControllerTest.createWithInvalidCodeFormatReturns400Problem` |
| 4. Duplicate code on create (ignoring case) → 409 RFC 7807, no duplicate persisted | 2, 4, 5, 6 | Unit: `LeaveTypeServiceTest.createRejectsDuplicateCodeIgnoringCaseWithConflict`; `@WebMvcTest`: `LeaveTypeControllerTest.createWithDuplicateCodeIgnoringCaseReturns409Problem`; Testcontainers: `LeaveTypeRepositoryTest.uniqueCodeConstraintRejectsDuplicateInsertIgnoringCase` |
| 5. HR updates `name` or `active` via `PUT`; reflected in `GET /api/v1/leave-types`; `code` unchanged | 1, 2, 3, 4, 5, 7 | Unit: `LeaveTypeServiceTest.updateChangesNameAndActiveKeepingCode`; `@WebMvcTest`: `LeaveTypeControllerTest.updateChangesNameAndActiveKeepsCodeReturns200`; Testcontainers: `LeaveTypeRepositoryTest.nameAndActiveUpdatePersistsWithUnchangedCode` |
| 6. HR `PUT` attempting to change `code` → 400 RFC 7807, stored code unchanged | 3, 4, 5, 6 | Unit: `LeaveTypeServiceTest.updateRejectsCodeChangeIgnoringCaseWithBadRequest`; `@WebMvcTest`: `LeaveTypeControllerTest.updateAttemptingCodeChangeIgnoringCaseReturns400Problem` |
| 7. HR `PUT` with missing required field or invalid body → 400 RFC 7807, existing type unchanged | 3, 4, 5, 6 | Unit: `LeaveTypeServiceTest.updateRejectsMissingOrInvalidFieldsWithBadRequest`; `@WebMvcTest`: `LeaveTypeControllerTest.updateWithMissingOrInvalidBodyReturns400Problem` |
| 8. HR `PUT` with unknown `leaveTypeId` → 404 RFC 7807, no create/update | 2, 3, 4, 5, 6 | Unit: `LeaveTypeServiceTest.updateRejectsUnknownIdWithNotFound`; `@WebMvcTest`: `LeaveTypeControllerTest.updateUnknownLeaveTypeIdReturns404Problem`; Testcontainers: `LeaveTypeRepositoryTest.unknownLeaveTypeIdReturnsEmpty` |
| 9. No delete operation exists; leave-type record is not deleted; deactivation via `PUT` | 2, 4, 5, 6 | `@WebMvcTest`: `LeaveTypeControllerTest.noDeleteLeaveTypeEndpointIsExposed`; Testcontainers: `LeaveTypeRepositoryTest.flywayMigrationsDoNotDeleteSeededLeaveTypes` |
| 10. Unauthenticated `GET` → 401 RFC 7807; authenticated `EMPLOYEE`/`MANAGER`/`HR` `GET` → all configured types with `active` flag | 1, 5, 6, 7 | `@WebMvcTest`: `LeaveTypeSecurityMvcTest.getLeaveTypesWithoutJwtReturns401Problem`, `LeaveTypeControllerTest.getLeaveTypesReturnsAllTypesWithActiveFlagForEmployeeManagerAndHr`; real-HTTP integration: `AuthenticationHeaderIT.unauthenticatedGetReturns401ProblemWithBearerChallenge`; Unit: `JwtRoleConverterTest.jwtRolesClaimMapsToSpringAuthorities` |
| 11. Unauthenticated or non-HR (`EMPLOYEE`/`MANAGER`) `POST`/`PUT` → 401/403 RFC 7807, no create/update; authorization from JWT `roles` claim | 1, 5, 6, 7 | `@WebMvcTest`: `LeaveTypeSecurityMvcTest.hrWritesWithoutJwtReturn401Problem`, `LeaveTypeSecurityMvcTest.hrWritesWithEmployeeOrManagerJwtReturn403Problem`; Unit: `JwtRoleConverterTest.jwtRolesClaimMapsToSpringAuthorities` |

## Verification

Exact commands from `profiles/java-spring.md`, from the project root:

```sh
docker compose up -d
mvn verify
mvn spring-boot:run
```

- `docker compose up -d` starts the local PostgreSQL used by the application and Testcontainers.
- `mvn verify` runs all unit tests, `@WebMvcTest` tests, and Testcontainers PostgreSQL tests, and executes the JaCoCo coverage check.
- **Coverage rule:** at least **80% line coverage for services** (`com.leavedesk.leavetype.service.LeaveTypeService`), enforced by the JaCoCo check during `mvn verify`.
- `mvn spring-boot:run` is the manual smoke check for Flyway bootstrap and `GET /api/v1/leave-types` using test-only JWTs with a `roles` claim carrying `EMPLOYEE` and `HR` plus an unauthenticated call.

## Dependencies and risks

- **Docker/PostgreSQL required** for Testcontainers and `docker compose up -d`; without a running Docker daemon `mvn verify` cannot pass.
- **JWT integration unspecified** (SDD §8, §12 item 8): issuer, signing-key/JWKS source, and `sub`/role claim names are not agreed. Configuration will be environment-driven with no committed secrets; test-only keys live under `src/test/resources`. Task 7 and the `mvn spring-boot:run` smoke check depend on agreeing these values.
- **Undocumented field rules** (analysis Still open #2): only `@NotBlank` on `code`/`name` and unique `code` are enforced; no regex, length, or case rules are invented.
- **Inactive types in the list endpoint** (analysis Still open #3): provisional behavior is to return all configured types with their `active` flag (no undocumented filter); a later human decision to filter inactive types would change Task 4/Task 8 and AC 5 test expectations.
- **Concurrent duplicate-code creation:** DB unique constraint (case-insensitive) plus service-level conflict translation prevents duplicates; `code` immutability is enforced in the service, not by a database trigger.

*Resolved by approval:* the three provisional items above (JWT integration, undocumented field rules, inactive types in the list endpoint) are now decided in [SCRUM-5 plan decisions](../docs/approvals/SCRUM-5-plan-decisions.md).

## Decisions needed from a human

1. **Decided — Default `active` value on `POST /api/v1/hr/leave-types`**, and whether any `code`/`name` character, length, or case-sensitivity rules should apply (analysis Still open #2). Decision: new leave types are active by default; `code` must be upper-case letters and underscores only and unique ignoring case. Approval: [SCRUM-5 plan decisions](../docs/approvals/SCRUM-5-plan-decisions.md).
2. **Decided — Whether `GET /api/v1/leave-types` returns inactive leave types** or only active ones (analysis Still open #3). Decision: return all leave types, each with its `active` flag. Approval: [SCRUM-5 plan decisions](../docs/approvals/SCRUM-5-plan-decisions.md).
3. **Decided — JWT issuer, key/JWKS source, and `sub`/role claim names** for local runtime and integration (SDD §8, §12 item 8). Decision: use test tokens for now, with roles from a `roles` claim and a local test signing key only (never committed as a real secret); the real issuer is decided later. Approval: [SCRUM-5 plan decisions](../docs/approvals/SCRUM-5-plan-decisions.md).

*Already decided (no human action needed):* RFC 7807 status codes (`400`, `401`, `403`, `404`, `409`), scope restricted to the 11 refined leave-type ACs, and commit format `SCRUM-<n>: <imperative summary>` (`docs/approvals/SCRUM-5-refinement.md`).

## Handoff

The Implementer should first read `AGENTS.md`, `profiles/java-spring.md`, `docs/sdd.md` (§3, §4, §5, §7, §8), `docs/stories/SCRUM-5-analysis.md`, `docs/approvals/SCRUM-5-refinement.md`, `docs/approvals/SCRUM-5-plan-decisions.md`, and Jira `SCRUM-5`, then start with **Task 1 (minimum project setup)**. The three human decisions above are decided; apply them in Tasks 2–4 and 7–11; do not implement other SDD modules, entities, or endpoints.

---

**11 tasks · 29 named tests planned (9 unit, 14 `@WebMvcTest`, 5 Testcontainers, 1 real-HTTP IT); 49 currently implemented after review fixes (13 unit, 21 `@WebMvcTest`, 6 Testcontainers, 9 real-HTTP IT) · 3 human decisions recorded** (default `active`/field rules, inactive types in `GET /api/v1/leave-types`, JWT issuer/claims/key source; [approval](../docs/approvals/SCRUM-5-plan-decisions.md)).

**Plan deviation:** `LeaveTypeServiceTest.updateRejectsMissingOrInvalidFieldsWithBadRequest` (planned in Task 8) was not written; AC 7 is verified by `LeaveTypeControllerTest.updateWithMissingOrInvalidBodyReturns400Problem`.
