# SCRUM-5 Verification — HR manages leave types

- Date: 2026-12-26
- Story: SCRUM-5 (Jira) — HR manages leave types
- Plan: `plans/SCRUM-5.md` (Status: In review)
- Scope verified: LeaveDesk leave-type module only (list/create/update, no delete), JWT role security, RFC 7807 errors, Flyway seed. No production code changed in this step.

## Commands run (exact)

Environment for Docker-backed tests (shell only, no secrets committed):

```sh
export DOCKER_HOST=unix://$HOME/.colima/default/docker.sock
export TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE=/var/run/docker.sock
```

Verification:

```sh
mvn clean verify
```

Per-break evidence (each break applied one at a time to a temporary copy workflow; `src/main` restored after each; `diff -r` confirmed identical before continuing):

```sh
# backup
cp -R src/main /private/var/folders/zj/1dkf9txs2h928xshfb2318sm0000gn/T/opencode/leavedesk-scrum5/src-main-backup

# after each break
mvn -o -q -Dtest=<TargetTest> test
rm -rf src/main && cp -R /private/var/folders/zj/1dkf9txs2h928xshfb2318sm0000gn/T/opencode/leavedesk-scrum5/src-main-backup src/main
diff -r src/main /private/var/folders/zj/1dkf9txs2h928xshfb2318sm0000gn/T/opencode/leavedesk-scrum5/src-main-backup
```

## Tests per class (after this step)

| Test class | Tests | Type | Notes |
|---|---:|---|---|
| `com.leavedesk.leavetype.service.LeaveTypeServiceTest` | 7 | Unit (JUnit 5 + Mockito) | Service rules: list, create, default active, duplicate conflict (pre-check + DB-race translation), update name/active, code immutability, unknown id. |
| `com.leavedesk.leavetype.api.LeaveTypeControllerTest` | 12 | `@WebMvcTest` | Controller/validation/RFC 7807 mapping; includes unexpected-500 leak guard added in this step. |
| `com.leavedesk.security.api.LeaveTypeSecurityMvcTest` | 4 | `@WebMvcTest` (real security filter chain) | 401 unauthenticated GET, 401 unauthenticated HR writes, 403 EMPLOYEE/MANAGER HR writes, 401 unauthenticated request to an unmatched path. |
| `com.leavedesk.security.api.JwtRoleConverterTest` | 2 | Unit | Known-role mapping + unknown-role rejection added in this step. |
| `com.leavedesk.leavetype.repository.LeaveTypeRepositoryTest` | 5 | Testcontainers PostgreSQL (`postgres:17-alpine`) | Flyway seed, case-insensitive unique code, update persistence, unknown id, no-delete-by-migration. |
| `com.leavedesk.security.api.AuthenticationHeaderIT` | 1 | Real-HTTP integration (`@SpringBootTest`, random port, Testcontainers) | Unauthenticated GET returns 401 + `application/problem+json` + `WWW-Authenticate: Bearer`. |

**Total:** 31 tests, 0 failures, 0 errors, 0 skipped (`mvn clean verify`).

## Coverage

- JaCoCo check: **PASS** (rule enforced in `mvn verify`).
- `com.leavedesk.leavetype.service.LeaveTypeService`: **100.0% line coverage** (27/27 lines covered, 0 missed).
- Project overall (JaCoCo report): 91% instruction coverage, 58% branch coverage (includes generated/config/error-handling plumbing outside the service-coverage gate; service gate is the story requirement).

## The seven deliberate breaks (before / after)

| # | Break (temporary, in `src/main` only) | Caught before? | Evidence before | Caught after? | Evidence after / note |
|---|---|---:|---|---:|---|
| 1 | No duplicate pre-check in `LeaveTypeService.create` (removed `existsByCodeIgnoreCase` guard) | Yes | `LeaveTypeServiceTest.createRejectsDuplicateCodeIgnoringCaseWithConflict` failed: expected `DuplicateLeaveTypeCodeException` but got `NullPointerException` (saveAndFlush stub returned null for the pre-check case). Caught, but indirectly (NPE) rather than by asserting the guard's conflict. | Yes (same test) | Existing test still fails with the break. No new test added; the existing test already detects the regression (indirectly). |
| 2 | No translation of database unique-constraint conflict in `LeaveTypeService.create` (removed `DataIntegrityViolationException` catch/translation) | Yes | `LeaveTypeServiceTest.createRejectsDuplicateCodeIgnoringCaseWithConflict` failed: expected `DuplicateLeaveTypeCodeException` but got `DataIntegrityViolationException`. | Yes (same test) | Existing test directly covers the DB-race translation path. |
| 3 | `active` not updated in `LeaveTypeService.update` (removed `setActive(...)`) | Yes | `LeaveTypeServiceTest.updateChangesNameAndActiveKeepingCode` failed: `active` expected `false` but was `true`. | Yes (same test) | Existing test directly covers name+active update. |
| 4 | HR endpoints open to every authenticated role (changed `/api/v1/hr/leave-types/**` from `hasRole("HR")` to `authenticated()`) | Yes | `LeaveTypeSecurityMvcTest.hrWritesWithEmployeeOrManagerJwtReturn403Problem` failed: expected 403 but was 500 (request reached controller; service mock un-stubbed). Caught, but via a 500 side effect. | Yes (same test) | Existing security MVC test still fails with the break; it asserts the 403 contract. |
| 5 | `anyRequest().permitAll()` in `SecurityConfig` (only `.anyRequest().authenticated()` changed) | **No** | Reproduced in an isolated copy of `src/main` with exactly that one-line `diff`: `mvn clean verify` passed 30/30 tests (`BUILD SUCCESS`), including 3/3 `LeaveTypeSecurityMvcTest` tests and the real-HTTP `AuthenticationHeaderIT`. | Yes (new test) | Added `LeaveTypeSecurityMvcTest.unauthenticatedRequestToUnmatchedPathReturns401Problem`: with break in place failed (`Status expected:<401> but was:<404>`); passes with production code restored. |
| 6 | Unknown roles accepted by `JwtRoleConverter` (removed `SUPPORTED_ROLES` filter) | **No** | `JwtRoleConverterTest.jwtRolesClaimMapsToSpringAuthorities` passed (it only asserted known roles map). No test asserted unknown roles are dropped. | Yes (new test) | Added `JwtRoleConverterTest.unknownRolesAreNotMappedToAuthorities`: with break in place failed (`expected [ROLE_EMPLOYEE] but was [ROLE_SUPERUSER, ROLE_ADMIN, ROLE_EMPLOYEE]`); passes with production code restored. |
| 7 | Unexpected exception message leaked by `GlobalExceptionHandler.handleUnexpected` (returned `ex.getMessage()`) | **No** | No test invoked the unexpected-exception handler. `-Dtest=GlobalExceptionHandler` matched no tests. | Yes (new test) | Added `LeaveTypeControllerTest.unexpectedFailureReturnsGeneric500ProblemWithoutLeakingDetails`: with break in place failed (`$.detail` expected `An unexpected error occurred` but was `db-password=super-secret`); passes with production code restored. |

**Score:** 4/7 breaks caught before → 7/7 caught after (3 new tests added).

**Correction (2026-12-26):** The first version of this report was wrong about break 5 (it claimed "caught, 3/3 security tests failed"). Reproduction with the exact one-line break shows it was missed: all 30 tests passed. The three existing `LeaveTypeSecurityMvcTest` cases call `/api/v1/leave-types` and `/api/v1/hr/leave-types/**`, which are governed by earlier explicit `requestMatchers` rules; `.anyRequest()` governs only paths no rule mentions. That also explains the other report's "missed, all 28 tests passed" (30 tests minus the 2 added earlier in this step for breaks 6 and 7). There is no saved log or artifact of the "caught 3/3" run, so what that run actually changed or executed cannot be proved; it cannot have been this exact break against this test suite.

## New tests added (this step)

1. `com.leavedesk.security.api.JwtRoleConverterTest#unknownRolesAreNotMappedToAuthorities`
   - **Protects:** only supported roles (`EMPLOYEE`, `MANAGER`, `HR`) become Spring authorities; unknown role strings from the JWT `roles` claim are ignored (prevents privilege/authority injection via unexpected role values).
   - **Behavior, not implementation:** asserts the resulting authority set, not the filter method.
   - **Proved:** fails with break 6, passes without it.

2. `com.leavedesk.leavetype.api.LeaveTypeControllerTest#unexpectedFailureReturnsGeneric500ProblemWithoutLeakingDetails`
   - **Protects:** unexpected failures return RFC 7807 500 with the generic detail `An unexpected error occurred` and do not leak exception messages (which may contain sensitive data).
   - **Behavior, not implementation:** asserts HTTP 500 + RFC 7807 fields/body detail; uses a controller-path exception to exercise the `@RestControllerAdvice` handler.
   - **Proved:** fails with break 7, passes without it.

3. `com.leavedesk.security.api.LeaveTypeSecurityMvcTest#unauthenticatedRequestToUnmatchedPathReturns401Problem`
   - **Protects:** the `.anyRequest().authenticated()` fallback requires authentication for paths no explicit rule mentions (401 RFC 7807 with `WWW-Authenticate: Bearer`).
   - **Behavior, not implementation:** asserts the filter-chain status and problem-details response for an unauthenticated `GET /api/v1/unconfigured`.
   - **Proved:** fails with break 5 (`Status expected:<401> but was:<404>`), passes without it.

## Misses not worth a new test (and why)

- **Break 1 (pre-check removed) — no new test added.** The existing `createRejectsDuplicateCodeIgnoringCaseWithConflict` already fails when the pre-check is removed. The failure mode is indirect (NPE because the save stub returns null) rather than a clean domain conflict; adding a second test would either duplicate the same scenario or over-specify implementation (e.g., verifying `existsByCodeIgnoreCase` was called). The meaningful behavior (duplicate code rejected with conflict) is already protected.
- **Break 4 (HR endpoint authenticated-but-not-role-restricted) — no new test added.** The existing security MVC test already fails. It fails with 500 because the request passes security and reaches an un-stubbed controller path; tightening it to require a specific 403-only failure mode would couple the test to mock wiring. The access-control contract (EMPLOYEE/MANAGER must get 403 RFC 7807) is already asserted by the existing test.
- **No `@WebMvcTest` for `GlobalExceptionHandler` in isolation.** The handler is exercised through controller/web-mvc slices; a standalone slice would require test-only controller scaffolding with no production value beyond the behavior test added.

## Not covered / still open (honest)

- No real JWT issuer/JWKS integration (by design): local HS256 test-signing-key only; real issuer/claims/key source remains a decided-later item per plan.
- No end-to-end HTTP test for create/update happy paths against a real running app (only repository IT uses real Postgres; controller/security slices use MockMvc; one real-HTTP IT covers unauthenticated GET 401).
- `mvn spring-boot:run` smoke check and `docker compose up -d` runtime smoke were not re-run in this verification step (Docker/Testcontainers tests did run during `mvn clean verify`; runtime smoke was covered by earlier plan steps). 
- Concurrency/race for duplicate create is covered at service unit level (DataIntegrityViolationException translation) and by DB unique constraint at repository level; no multi-threaded integration race test.
- `active` defaulting is covered at service + controller; repository does not assert a DB default beyond schema `DEFAULT TRUE` being present.
- Branch coverage overall is 58% (below line coverage) because error/infra branches outside the SCRUM-5 service gate are not fully exercised; the enforced gate (service line coverage >= 80%) passes at 100%.
- No deletion endpoint is exposed (405 covered) and migrations do not delete seed rows (covered); there is no DB-level guard preventing manual out-of-band deletion.

## Production code status

- Production code (`src/main`) was modified only temporarily for each deliberate break and restored after each break.
- Final check: `diff -r src/main /private/var/folders/zj/1dkf9txs2h928xshfb2318sm0000gn/T/opencode/leavedesk-scrum5/src-main-backup` => **no differences** (identical).
- `mvn clean verify` was run after restoration and after adding tests (31 tests, 0 failures, 0 errors, 0 skipped): **BUILD SUCCESS**.

## After the review (2026-12-27)

- Plan status: `plans/SCRUM-5.md` is **In review**.
- Command run with the Docker variables above: `mvn clean verify`
- Result: **49 tests, 0 failures, 0 errors, 0 skipped** (`BUILD SUCCESS`).

| Test class | Tests | Type | Notes |
|---|---:|---|---|
| `com.leavedesk.leavetype.service.LeaveTypeServiceTest` | 9 | Unit (JUnit 5 + Mockito) | Added non-duplicate integrity and user-text index-name tests. |
| `com.leavedesk.leavetype.api.LeaveTypeControllerTest` | 16 | `@WebMvcTest` | Added `415`/`406`, framework `4xx`, logging and integrity tests; create asserts no `Location`. |
| `com.leavedesk.security.api.LeaveTypeSecurityMvcTest` | 5 | `@WebMvcTest` (real security filter chain) | Added authenticated request to an unmatched path returns `403`. |
| `com.leavedesk.security.api.JwtRoleConverterTest` | 4 | Unit | Added exact role-list and single-string role tests. |
| `com.leavedesk.leavetype.repository.LeaveTypeRepositoryTest` | 5 | Testcontainers PostgreSQL (`postgres:17-alpine`) | Unchanged. |
| `com.leavedesk.leavetype.service.LeaveTypeServiceIT` | 1 | Testcontainers PostgreSQL (`@DataJpaTest`) | Added concurrent unique-index violation mapping test. |
| `com.leavedesk.security.api.AuthenticationHeaderIT` | 2 | Real-HTTP integration (`@SpringBootTest`, random port, Testcontainers) | Added firewall-rejected path returns `400` instead of an error-dispatch `401`. |
| `com.leavedesk.security.api.SignedTokenIT` | 7 | Real-HTTP integration (`@SpringBootTest`, random port, Testcontainers) | Added signed-token tests: all roles read, HR create/update, non-HR `403`, wrong key/expired/wrong issuer/malformed `401`. |

- JaCoCo check: **PASS**.
- `com.leavedesk.leavetype.service.LeaveTypeService`: **100.0% line coverage** (34/34 lines covered, 0 missed).
- Project overall (JaCoCo report): 93.8% line coverage (183/195), 94.4% instruction coverage (789/836), 76.3% branch coverage (29/38).
- These numbers supersede the old counts where they differ. The old results above are kept unchanged as history. The old limit "no end-to-end HTTP create/update test, only one real-HTTP IT" is solved by `SignedTokenIT`; tests need only Docker, and the signing key is used as plain UTF-8 text, not decoded from Base64.
