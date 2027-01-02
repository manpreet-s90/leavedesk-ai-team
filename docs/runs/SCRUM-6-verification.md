# SCRUM-6 Verification — HR manages the company holiday calendar

- Date: 2027-01-01
- Story: SCRUM-6 (Jira) — HR manages the company holiday calendar
- Plan: `plans/SCRUM-6.md` (Status: In progress; documentation status is recorded in the plan by the Orchestrator)
- Scope verified: LeaveDesk holiday module only — list/create/update/delete through the four SDD §5 holiday endpoints, the optional four-digit `year` filter, JWT role authorization, RFC 7807 errors, Flyway `V3` migration and the in-process `findHolidayDatesBetween` lookup. No leave-request feature. No production code changed in this verification step.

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

Result: **BUILD SUCCESS** — 115 tests, 0 failures, 0 errors, 0 skipped (14 test classes, transcripts in `target/surefire-reports/`).

The deliberate rule break below was applied only to a separate copy of the project outside the repository, and that copy was removed afterwards; the real tree was not modified (see "Production code status").

## Tests per class (after this step)

| Test class | Tests | Type | Notes |
|---|---:|---|---|
| `com.leavedesk.holiday.service.HolidayServiceTest` | 17 | Unit (JUnit 5 + Mockito) | SCRUM-6 (new). List (all, year range, empty year, field mapping), create (save, duplicate pre-check, unique-constraint race translation, other integrity violation not translated), update (replace, self-date not a conflict, move to another holiday's date rejected and unchanged, race translation, unknown id), delete (existing, unknown), `findHolidayDatesBetween` (inclusive range, empty range). |
| `com.leavedesk.holiday.api.HolidayControllerTest` | 26 | `@WebMvcTest` | SCRUM-6 (new). 23 methods: 22 `@Test` plus 1 `@ParameterizedTest` with 4 invalid-year cases (`202`, `20261`, `abcd`, empty `year=`). 201 with no `Location`, 200 update, 204 delete, 400 validation/type-mismatch/malformed body, 404 unknown id, 409 duplicate date and other integrity violation, 415/406, unlisted holiday paths not exposed, unexpected 500 without leak. |
| `com.leavedesk.security.api.HolidaySecurityMvcTest` | 5 | `@WebMvcTest` (real security filter chain) | SCRUM-6 (new). Unauthenticated GET 401 + `WWW-Authenticate: Bearer`, unauthenticated HR writes 401, EMPLOYEE/MANAGER HR writes 403 RFC 7807 (service not invoked), HR writes allowed, unlisted holiday paths/methods denied by `denyAll`. The optional F8 role-matrix test is omitted per `docs/approvals/SCRUM-6-decisions.md`. |
| `com.leavedesk.holiday.repository.HolidayRepositoryTest` | 8 | Testcontainers PostgreSQL (`postgres:17-alpine`) | SCRUM-6 (new). Flyway `V3` creates an empty `holiday` table with no seed (D4), leave-type seed intact, `holiday_date_unique` rejects a duplicate date, ascending date order, inclusive year-boundary range, `existsByDate`/`existsByDateAndIdNot`, delete row and unknown id, holiday writes leave `leave_type` data unchanged. |
| `com.leavedesk.holiday.service.HolidayServiceIT` | 2 | Testcontainers PostgreSQL | SCRUM-6 (new). Concurrent insert and concurrent move violating `holiday_date_unique` still report a duplicate-date conflict, with the stored row unchanged for the move. |
| `com.leavedesk.holiday.api.HolidaySignedTokenIT` | 8 | Real-HTTP integration (`@SpringBootTest`, random port, Testcontainers, runtime-generated HS256 key) | SCRUM-6 (new). Missing token on list 401 + Bearer, all three roles read, HR create/update/delete end to end, duplicate create 409, duplicate move 409, invalid payload and invalid year 400, EMPLOYEE/MANAGER holiday writes 403, wrong-key token 401. |
| `com.leavedesk.leavetype.service.LeaveTypeServiceTest` | 9 | Unit (JUnit 5 + Mockito) | SCRUM-5, unchanged — still green. |
| `com.leavedesk.leavetype.api.LeaveTypeControllerTest` | 16 | `@WebMvcTest` | SCRUM-5, unchanged — still green. |
| `com.leavedesk.security.api.LeaveTypeSecurityMvcTest` | 5 | `@WebMvcTest` (real security filter chain) | SCRUM-5, unchanged — still green. |
| `com.leavedesk.security.api.JwtRoleConverterTest` | 4 | Unit | SCRUM-5, unchanged — still green. |
| `com.leavedesk.leavetype.repository.LeaveTypeRepositoryTest` | 5 | Testcontainers PostgreSQL (`postgres:17-alpine`) | SCRUM-5, unchanged — still green. |
| `com.leavedesk.leavetype.service.LeaveTypeServiceIT` | 1 | Testcontainers PostgreSQL (`@DataJpaTest`) | SCRUM-5, unchanged — still green. |
| `com.leavedesk.security.api.AuthenticationHeaderIT` | 2 | Real-HTTP integration (`@SpringBootTest`, random port, Testcontainers) | SCRUM-5, unchanged — still green. |
| `com.leavedesk.security.api.SignedTokenIT` | 7 | Real-HTTP integration (`@SpringBootTest`, random port, Testcontainers) | SCRUM-5, unchanged — still green. |

**Totals:** 115 tests, 0 failures, 0 errors, 0 skipped — 66 new SCRUM-6 tests and 49 existing SCRUM-5 tests (unchanged and green).

**By type:** 30 unit (13 existing + 17 new), 52 `@WebMvcTest` (21 existing + 31 new), 16 Testcontainers PostgreSQL (6 existing + 10 new), 17 real-HTTP integration (9 existing + 8 new) = 115.

## Coverage

- JaCoCo `check`: **PASS** (rule enforced in `mvn verify`; the existing `com.leavedesk.*.service.*Service` line-coverage gate covers `HolidayService` without any `pom.xml` change).
- `com.leavedesk.holiday.service.HolidayService`: **97.83% line coverage** (45/46 lines covered, 1 missed) and **94.4% branch coverage** (17/18); instruction coverage 99.0% (201/203).
  - The one missed line is the `throw ex` non-duplicate integrity rethrow inside `update` (the counterpart path is covered in `create`). The behaviour is still asserted for `create` (`createDoesNotTranslateOtherIntegrityViolationToDuplicateDate`) and covered indirectly for `update` through the constraint-name translation test.
- `com.leavedesk.leavetype.service.LeaveTypeService`: **100.0% line coverage** (34/34) — unchanged.
- `com.leavedesk.holiday.api.HolidayController`: 100% line (10/10) and 100% branch (2/2).
- Project overall (JaCoCo report, `target/site/jacoco/jacoco.csv`): 95.4% line coverage (270/283), 96.0% instruction coverage (1169/1218), 82.8% branch coverage (48/58).

## The deliberate rule break (before / after)

One rule was broken on purpose in an **external copy** of the project (outside the repository, removed afterwards) to show the tests detect it. The real tree was not changed for the break.

| # | Break (in the external copy only) | Caught? | Evidence | Note |
|---|---|---:|---|---|
| 1 | HR-only holiday writes opened to every allowed role — `SecurityConfig` line 96 `.requestMatchers("/api/v1/hr/holidays/**").hasRole("HR")` changed to `.hasAnyRole("EMPLOYEE", "MANAGER", "HR")` | Yes | `mvn -Dtest=HolidaySecurityMvcTest,HolidaySignedTokenIT test` in the copy → BUILD FAILURE, tests run 13, failures 2: (1) `HolidaySecurityMvcTest.hrHolidayWritesWithEmployeeOrManagerJwtReturn403Problem` — `Status expected:<403> but was:<201>`; (2) `HolidaySignedTokenIT.employeeAndManagerHolidayWritesReturn403Problem` — expected `<403>` but was `<201>` (created holiday JSON returned). | Both AC 16 tests noticed the break: the MVC slice test at the filter-chain level and the real-HTTP signed-token test. Both fail by status mismatch, not by a crash. |

**Score:** 1/1 break caught (2 independent tests). No new tests were needed for this break; the existing AC 16 tests already detect it.

## Not covered / still open (honest)

- **Runtime smoke not run.** The plan's smoke table (`docker compose up -d`, `mvn spring-boot:run` with test-only HS256 JWTs per role) was **not** executed in this verification step: the running `leavedesk-app` and `leavedesk-postgres` containers must not be touched and occupy port 8080. Runtime smoke is left to the later deployment/human stage. Everything in that table that has an automated counterpart is covered by the six SCRUM-6 test classes above.
- **PR review pending.** No pull request review has run yet; the plan does not yet show a review outcome, and no review findings are reflected in this document.
- **AC 14 end-to-end deferred.** There is no leave-request module, table, or view yet, so the end-to-end check that existing leave requests keep their persisted leave-day counts after a holiday change cannot be executed here. Per D7 it is verified in SCRUM-9/SCRUM-10. What is verified for AC 14 in this story: `HolidayService` depends only on `HolidayRepository` (structural invariant, confirmed by review and by `verifyNoMoreInteractions` in `HolidayServiceTest.createSavesHolidayWithDateAndName`), and `HolidayRepositoryTest.holidayWritesLeaveLeaveTypeDataUnchanged` shows holiday create/update/delete leave existing leave-type data untouched.
- **No real JWT issuer.** As recorded for SCRUM-5 and reconfirmed in `docs/approvals/SCRUM-6-decisions.md`, only local HS256 test tokens signed at test runtime are used; roles come from the `roles` claim. The real issuer, key/JWKS source, and claim names remain an open gate-1 confirmation.
- **Optional F8 role-matrix test not written.** An authenticated caller whose JWT roles include none of `EMPLOYEE`, `MANAGER`, `HR` is not asserted in a SCRUM-6 test, because the optional F8 clause was not added to AC 15 (D8 / decision record). The existing `denyAll` behaviour is unchanged and exercised by the unlisted-path test.
- **`findHolidayDatesBetween` has no caller yet.** The internal lookup is unit-tested only; its consumer is the Leave Request working-day calculator in SCRUM-9.
- **No date or name restrictions to verify.** AC 13 is covered by the absence of any such rule (unit and repository tests use past, boundary and repeated-name dates); there is no dedicated negative rule to assert.
- **`HolidayService` line coverage is 97.83%, not 100%.** The single missed line is the non-duplicate integrity rethrow in `update` (see Coverage). The enforced gate (>= 80%) passes; no test was added solely to reach 100% because the equivalent branch is already asserted for `create`.

## Production code status

- The real tree was **not** modified by this verification step: no temporary break, no restored file, no `src/main` edit. The deliberate rule break was made in an external copy of the project and that copy was removed afterwards.
- `mvn clean verify` was run on the unmodified real tree: **115 tests, 0 failures, 0 errors, 0 skipped — BUILD SUCCESS**.
- The running `leavedesk-app` and `leavedesk-postgres` containers were left untouched and still running.
