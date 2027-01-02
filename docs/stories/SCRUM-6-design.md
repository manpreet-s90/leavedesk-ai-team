# Story Design — SCRUM-6: HR manages the company holiday calendar

**Role:** Architect (`agents/architect.md`)
**Date:** 2027-01-01
**Jira:** SCRUM-6 (read-only; Story, To Do, 8 draft ACs, 0 comments)
**Sources (read-only):** `docs/sdd.md` (approved at human gate 1, 2026-12-21 — not modified), `docs/pdd.md`, `docs/approvals/LD-1-sdd-gate.md`, `docs/stories/SCRUM-6-product-analysis.md`, `docs/approvals/SCRUM-5-refinement.md`, `docs/approvals/SCRUM-5-plan-decisions.md`, `docs/adr/0001`–`0003`, `profiles/java-spring.md`, `AGENTS.md`, and the SCRUM-5 implementation for consistency.

Labels used below: **[SDD]** = already fixed by the approved SDD or a recorded human decision; **[PROPOSAL]** = the SDD is silent and this design proposes a default that needs a human decision before implementation (see §10).

---

## 1. Scope and SDD grounding

### 1.1 SDD sections that define this design

| SDD section | What it fixes for SCRUM-6 |
|---|---|
| §3 Modules | Holiday module: "HR maintenance and lookup of company holidays used in working-day calculations" (FR-6, FR-7). |
| §4 Data model | `Holiday`: `id` (UUID PK in ER diagram), `date` (unique, `date` type), `name`. One company-wide list (also §12 item 4, decided at gate 1). No `active` flag. Flyway bootstrap data is stated only for `LeaveType`. |
| §5 API design | Endpoints and roles: `GET /api/v1/holidays?year={year}` (EMPLOYEE, MANAGER, HR); `POST /api/v1/hr/holidays`, `PUT /api/v1/hr/holidays/{holidayId}`, `DELETE /api/v1/hr/holidays/{holidayId}` (HR). Optional `year` filter, four-digit year when supplied. Creating or moving a holiday to an already-used date → `409 Conflict`. Edits affect new submissions only; persisted `leaveDays` is not recalculated. All failures use RFC 7807. |
| §7 Business rule placement | "HR maintains holidays" → Holiday module + HR-authorized create/update/delete API; reject duplicate dates; do not retroactively recalculate persisted request days. Holiday exclusion lives in the Leave Request working-day calculator, using Holiday module data. |
| §8 Security | HR-only configuration endpoints restricted to `HR`; JWT role authorization (`EMPLOYEE`, `MANAGER`, `HR`). |
| §10 Implementation conventions | `com.leavedesk.<module>.{api,service,domain,repository}`; constructor injection; record DTOs; Jakarta Bean Validation; global RFC 7807; Flyway migrations; service unit tests, `@WebMvcTest`, Testcontainers PostgreSQL; ≥80% service line coverage. |
| §11 Traceability | FR-6 → Holiday endpoints; FR-7 → Leave Request calculation using Holiday data. |
| §12 item 4 | One company-wide holiday list for v1 (decided). |

### 1.2 SDD compliance statement

**This design stays within the approved SDD. No SDD change or re-approval is required**, provided the human accepts the items marked **[PROPOSAL]** in §10. Nothing here adds a user-visible endpoint, module, data field, or business rule beyond SDD §3/§4/§5/§7.

The following alternatives are **not** in this design because they would require an SDD change/re-approval and are therefore not decided here: a soft-delete/`active` flag on holidays (SDD §4 defines no `active` field), multiple/regional calendars (decided out at gate 1 and out of scope in the story), restrictions on which dates HR may maintain (past dates, weekends, year bounds — SDD states none), retroactive recalculation of request days (contradicts SDD §5/§7), or any new user-visible lookup endpoint (SDD §5 endpoint table is closed).

### 1.3 In scope / out of scope for SCRUM-6

- **In scope:** `holiday` schema (V3 migration), Holiday module persistence and service, the four SDD holiday endpoints, HR/role authorization rules, RFC 7807 error mapping for holiday errors, a minimal in-process holiday date lookup for later working-day calculation (§7), tests and coverage.
- **Out of scope:** leave-request module, working-day calculation and its ACs (SCRUM-9), leave-request views (SCRUM-10), manager decisions (SCRUM-11), leave quotas/balances (SCRUM-7/8), holiday seed data, automatic imports, regional calendars, any change to existing leave-type behaviour.

---

## 2. Module and package shape

New module under the profile's package layout; no new Maven dependencies and no new configuration properties (validation, JPA, Flyway, security starters already present in `pom.xml`).

```text
src/main/java/com/leavedesk/holiday/
├── api/
│   ├── HolidayController.java          # GET /api/v1/holidays, POST/PUT/DELETE /api/v1/hr/holidays...
│   ├── HolidayCreateRequest.java       # record (date, name)
│   ├── HolidayUpdateRequest.java       # record (date, name)
│   └── HolidayResponse.java            # record (id, date, name)
├── service/
│   └── HolidayService.java             # list/create/update/delete + in-process lookup (§7)
├── domain/
│   ├── Holiday.java                    # JPA entity
│   ├── DuplicateHolidayDateException.java
│   └── HolidayNotFoundException.java
└── repository/
    └── HolidayRepository.java          # Spring Data JPA
```

Reuse of existing shared code (no new security or error packages):

- **Security:** `com.leavedesk.security.api.SecurityConfig` / `JwtRoleConverter` — only new route matchers in `SecurityConfig` (§6). Existing `RestAuthenticationEntryPoint` (401) and `RestAccessDeniedHandler` (403) already return RFC 7807 bodies and are unchanged.
- **Errors:** extend the existing `com.leavedesk.error.api.GlobalExceptionHandler` (`@RestControllerAdvice`) with holiday exception handlers and one missing framework handler (§5.3), mirroring how SCRUM-5 added leave-type handlers. `ProblemDetails` is reused unchanged. As in SCRUM-5, the shared error module imports the module's domain exceptions (existing pattern: `error.api` imports `leavetype.domain`).

Conventions followed: constructor injection, no Lombok, Java records for DTOs, `@Transactional` on the service, Jakarta Bean Validation on request records, entity style mirroring `LeaveType` (`@UuidGenerator`, protected no-arg constructor, mutable setters only for fields HR may change).

---

## 3. Data model and migration

### 3.1 Flyway migration

New migration next to V1/V2 (the only existing migrations): `src/main/resources/db/migration/V3__create_holiday.sql`:

```sql
CREATE TABLE holiday (
    id UUID PRIMARY KEY,
    date DATE NOT NULL,
    name VARCHAR NOT NULL,
    CONSTRAINT holiday_date_unique UNIQUE (date)
);
```

- `id UUID PRIMARY KEY` — matches ER diagram (`uuid id PK`) and `leave_type.id`.
- `date DATE NOT NULL` — the calendar date of the holiday, unique per SDD §4. The named constraint `holiday_date_unique` is required so the service can translate a concurrent unique violation by constraint name (same technique as SCRUM-5's `leave_type_code_upper_idx`).
- `name VARCHAR NOT NULL` — holiday name, no uniqueness rule (SDD §4 declares only `date` unique).
- No `active` column (SDD §4 Holiday has no `active` flag).
- No foreign keys or additional check constraints: keep the schema to exactly the SDD fields.

### 3.2 Seed data

**No seed migration (no V4).** SDD §4 specifies Flyway bootstrap data for `LeaveType` only (`CASUAL`, `SICK`, `EARNED`); the client brief supplies no holiday dates, and the repository has no holiday seed. The holiday list therefore starts empty and `GET /api/v1/holidays` returns `200 OK` with `[]` until HR creates holidays. This matches product-analysis assumption A1/OQ-6; confirmation recorded as D4 in §10.

### 3.3 Entity mapping

`com.leavedesk.holiday.domain.Holiday` (`@Entity @Table(name = "holiday")`), mirroring `LeaveType`:

| Field | Mapping | Notes |
|---|---|---|
| `id` | `@Id @UuidGenerator @Column(name = "id", nullable = false, updatable = false)` `UUID` | generated on insert |
| `date` | `@Column(name = "date", nullable = false)` `LocalDate` | mutable (moving a holiday is an SDD scenario) |
| `name` | `@Column(name = "name", nullable = false)` `String` | mutable |

Hibernate runs with `ddl-auto: validate`, so the entity must match V3 exactly. Flyway owns the unique constraint.

---

## 4. Domain and service behavior

### 4.1 Rule inventory (source-tagged)

| Behavior | Source |
|---|---|
| One company-wide holiday list; fields `id`, `date`, `name`; `date` unique. | [SDD] §4, §12 item 4 |
| List returns all configured holidays; optional `year` filter restricts to holidays whose `date` falls in that calendar year; supplied year must be a four-digit year. | [SDD] §5 (calendar-year reading of "for that year" follows SDD §4 `date` and §12 item 2; empty valid year → `200 []` is [PROPOSAL] D3) |
| Create or move to an already-used date → `409 Conflict`. | [SDD] §5, §7 |
| HR may create, update, delete holidays; no other role may write. | [SDD] §5, §7, §8 |
| Removing a holiday deletes the record (no `active` flag exists). | [SDD] §4 + §5 `DELETE` + §7 "create/update/delete" |
| Holiday changes never recalculate persisted leave-request days. | [SDD] §5, §7 |
| Update keeps the holiday's own current date without a self-conflict. | [PROPOSAL] D2 (grounded in AC 4 wording "move **another** holiday to that date") |
| Unknown `holidayId` on `PUT`/`DELETE` → `404 Not Found` (RFC 7807), nothing changed. | [PROPOSAL] D2 (SCRUM-5 precedent for unknown ID) |
| List ordering: `date` ascending. | [PROPOSAL] D1 (SDD fixes ordering only for the manager list) |
| List filtered year semantics: `date >= Jan 1` and `date <= Dec 31` of the supplied year. | [SDD] reading of §5 "for that year" (recorded with D3) |
| No restrictions on past dates, weekend dates, or year range; duplicate names on different dates allowed. | [PROPOSAL] D5 / [SDD] §4 (only `date` unique; SDD states no date restrictions) |
| `date` is required; `name` is required and non-blank; no length limit, no trimming/normalisation. | [PROPOSAL] D6 (mirrors SCRUM-5's `@NotBlank`-only field rules) |

### 4.2 Service methods

`com.leavedesk.holiday.service.HolidayService` (constructor-injected `HolidayRepository`, no other dependencies):

1. **`list(Integer year)`** — `@Transactional(readOnly = true)`.
   - `year == null`: `holidayRepository.findAllByOrderByDateAsc()`.
   - otherwise: `holidayRepository.findByDateBetweenOrderByDateAsc(LocalDate.of(year, 1, 1), LocalDate.of(year, 12, 31))`.
   - Maps to `HolidayResponse`; valid year with no matches returns an empty list.
2. **`create(HolidayCreateRequest request)`** — `@Transactional`.
   - Pre-check `existsByDate(request.date())` → throw `DuplicateHolidayDateException` (409).
   - Save with `saveAndFlush` so a concurrent insert that wins the unique constraint is caught in the service and translated, mirroring SCRUM-5: walk the cause chain for `org.hibernate.exception.ConstraintViolationException`, compare constraint name to `holiday_date_unique`; translate only that constraint to `DuplicateHolidayDateException(date, cause)`, rethrow any other `DataIntegrityViolationException` (handled generically as 409 by the existing handler).
3. **`update(UUID holidayId, HolidayUpdateRequest request)`** — `@Transactional`.
   - Load `findById` → absent throws `HolidayNotFoundException` (404).
   - Full replacement of `date` and `name` (D2). If `request.date()` differs from the stored date and `existsByDateAndIdNot(request.date(), holidayId)` → `DuplicateHolidayDateException` (409). Re-sending the holiday's own current date is never a conflict (the `IdNot` query excludes the holiday itself).
   - Set `date` and `name`, `saveAndFlush`; translate the same unique-constraint race to `DuplicateHolidayDateException`. A rejected move leaves the existing holiday unchanged (original `date`/`name` in the database).
4. **`delete(UUID holidayId)`** — `@Transactional`.
   - Load `findById` → absent throws `HolidayNotFoundException` (404), nothing deleted.
   - Hard delete via `holidayRepository.delete(holiday)`; no return body. Deleting a date that past requests may have spanned has no effect on any stored request data (none exists yet; §8).
5. **`findHolidayDatesBetween(LocalDate startInclusive, LocalDate endInclusive)`** — `@Transactional(readOnly = true)`; the in-process lookup for §7 (OQ-9): returns `Set<LocalDate>` of holiday dates in the inclusive range, backed by `holidayRepository.findByDateBetweenOrderByDateAsc(startInclusive, endInclusive)`. No weekend logic, no day counting — that belongs to the Leave Request calculator (SCRUM-9). Caller guarantees `startInclusive <= endInclusive`; an empty-matching range returns an empty set.

### 4.3 Repository

`com.leavedesk.holiday.repository.HolidayRepository extends JpaRepository<Holiday, UUID>`:

```java
List<Holiday> findAllByOrderByDateAsc();
List<Holiday> findByDateBetweenOrderByDateAsc(LocalDate startInclusive, LocalDate endInclusive);
boolean existsByDate(LocalDate date);
boolean existsByDateAndIdNot(LocalDate date, UUID id);
```

---

## 5. API contract

All paths under `/api/v1`, JSON (`application/json`), RFC 7807 (`application/problem+json`) for errors, JWT authentication required for every endpoint. Requests/responses use the SDD §4 fields only.

### 5.1 Endpoints

| Method | Path | Role | Request body | Success (`[PROPOSAL]` D1) | Errors |
|---|---|---|---|---|---|
| `GET` | `/api/v1/holidays?year={year}` | EMPLOYEE, MANAGER, HR | none | `200 OK`, JSON array of `HolidayResponse` (possibly empty) | `400` invalid year; `401`; `403` |
| `POST` | `/api/v1/hr/holidays` | HR | `HolidayCreateRequest` | `201 Created` with `HolidayResponse` body; no `Location` header (SCRUM-5 precedent) | `400`; `401`; `403`; `409` duplicate date |
| `PUT` | `/api/v1/hr/holidays/{holidayId}` | HR | `HolidayUpdateRequest` (full replacement) | `200 OK` with updated `HolidayResponse` | `400`; `401`; `403`; `404` unknown ID; `409` duplicate date |
| `DELETE` | `/api/v1/hr/holidays/{holidayId}` | HR | none | `204 No Content`, no body | `401`; `403`; `404` unknown ID |

Notes:
- `GET` requires authentication (SDD §5 intro, §8): unauthenticated callers receive `401`, not `403` (existing filter-chain behaviour).
- No other methods or paths are exposed for holidays (`GET /api/v1/holidays/{id}` is not in SDD §5 and is not added). Existing `anyRequest().denyAll()` keeps unlisted paths denied.
- Only the four SDD §5 holiday rows are implemented; no leave-request, quota, balance, or import endpoint is added.

### 5.2 DTOs (Java records, Jakarta Bean Validation)

```java
public record HolidayCreateRequest(
        @NotNull LocalDate date,
        @NotBlank String name) {}

public record HolidayUpdateRequest(
        @NotNull LocalDate date,
        @NotBlank String name) {}

public record HolidayResponse(
        UUID id,
        LocalDate date,
        String name) {}
```

- `date` serialises/deserialises as ISO-8601 `yyyy-MM-dd` (Jackson's default for `LocalDate`); a missing or malformed date string fails validation/body parsing and returns `400`. [PROPOSAL] D6
- `name` is required and non-blank; no length limit or whitespace normalisation. [PROPOSAL] D6
- `PUT` uses the same full representation as create (`date` and `name` both required) per D2. Two separate record names mirror SCRUM-5's `LeaveTypeCreateRequest`/`LeaveTypeUpdateRequest` naming even though the fields coincide.
- Controller signature for the year filter: `list(@RequestParam(required = false) @Pattern(regexp = "\\d{4}") String year)` → parses to `Integer` and calls `HolidayService.list(year)`. Constraint evaluation uses Spring's controller method validation; a failing `year` raises `HandlerMethodValidationException`, which §5.3 maps to the standard `400 Request validation failed` problem. Because the validation is on the endpoint, an invalid `year` returns `400` for any allowed role (EMPLOYEE, MANAGER, HR). The exact accepted year set is D3.

### 5.3 Error mapping (RFC 7807)

Existing handlers in `GlobalExceptionHandler` already cover: Bean Validation failures (`MethodArgumentNotValidException`), unreadable body, type mismatches (invalid UUID path, non-integer parameter), `413`/`415`/`406`, `405`, `401`, `403`, generic `DataIntegrityViolationException` → `409 Conflict` ("Request conflicts with existing data"), and unexpected → `500`. Additions for SCRUM-6:

| Condition | Status | `detail` | Where |
|---|---|---|---|
| `DuplicateHolidayDateException` | `409 Conflict` | `Holiday date already exists` | new handler in `GlobalExceptionHandler` |
| `HolidayNotFoundException` | `404 Not Found` | `Holiday not found` | new handler in `GlobalExceptionHandler` |
| `HandlerMethodValidationException` (invalid `year` constraint on the controller parameter) | `400 Bad Request` | `Request validation failed` | add to the existing `handleBadRequest` exception list |
| Missing/malformed `date`, blank `name`, malformed JSON body | `400 Bad Request` | `Request validation failed` | existing handlers |
| Non-UUID `{holidayId}` in path | `400 Bad Request` | `Request validation failed` | existing `MethodArgumentTypeMismatchException` handler |
| Other `DataIntegrityViolationException` | `409 Conflict` | `Request conflicts with existing data` | existing handler (logs unexpected error) |
| Unauthenticated | `401 Unauthorized` | `Authentication required` + `WWW-Authenticate: Bearer` | existing `RestAuthenticationEntryPoint` |
| Authenticated, wrong role | `403 Forbidden` | `Access denied` | existing `RestAccessDeniedHandler` |

All bodies are the existing `ProblemDetails` record (`type` `about:blank`, `title`, `status`, `detail`, `instance`), matching SCRUM-5 tests. Validation and domain errors never persist partial changes (`@Transactional` rollback; pre-checks happen before mutation).

---

## 6. Security changes

Single file change: add two request matchers to `SecurityConfig.securityFilterChain` **before** `anyRequest().denyAll()`, placed next to the existing leave-type matchers and preserving every existing rule:

```java
.requestMatchers(HttpMethod.GET, "/api/v1/holidays")
    .hasAnyRole("EMPLOYEE", "MANAGER", "HR")
.requestMatchers("/api/v1/hr/holidays/**")
    .hasRole("HR")
```

- `GET /api/v1/holidays` (with or without `year`) is allowed for any of the three JWT roles (SDD §5, §8).
- `/api/v1/hr/holidays/**` (covering `POST /api/v1/hr/holidays` and `PUT`/`DELETE /api/v1/hr/holidays/{holidayId}`) is HR only; `EMPLOYEE` and `MANAGER` receive `403`. The existing SCRUM-5 leave-type rules prove this matcher form covers the collection path as well as sub-paths.
- `anyRequest().denyAll()` is kept: unlisted holiday paths/methods (e.g. `POST /api/v1/holidays`, `GET /api/v1/holidays/{id}`) stay denied (`401` unauthenticated, `403` authenticated).
- Authentication remains the existing stateless JWT resource-server setup with the `roles` claim mapped by `JwtRoleConverter` (local test tokens only; real issuer still a client confirmation per SDD §12 item 8). Existing 401/403 RFC 7807 handlers are reused unchanged.
- No authentication/authorization logic belongs in the controller or service for roles; HR-only is enforced by the filter chain. No employee-identity lookup is needed (holidays are company-wide, not employee-scoped).

---

## 7. Internal lookup boundary (OQ-9)

**Recommendation: SCRUM-6 delivers a minimal in-process holiday date lookup; it does not add user-visible endpoints or calculation acceptance criteria.**

Grounded in the SDD:
- §3 assigns the Holiday module "HR maintenance **and lookup** of company holidays used in working-day calculations".
- §2 states modules communicate through application services in-process and cross-module workflows use explicit service interfaces within the same application.
- §6 "Apply for leave" flow shows the Leave Request service calling the Holiday service ("Count working days") so the calculator uses Holiday module data; §7 places the calendar/working-day calculation in the Leave Request domain service "using Holiday module data".

Delivered shape (no calculation logic in SCRUM-6):
- Public method on `HolidayService`: `Set<LocalDate> findHolidayDatesBetween(LocalDate startInclusive, LocalDate endInclusive)` (inclusive range, backed by `HolidayRepository.findByDateBetweenOrderByDateAsc`).
- Weekend handling, working-day counting, cross-year splitting, and persistence of `leaveDays` remain entirely in SCRUM-9's Leave Request calculator; the lookup only answers "which configured holiday dates fall in this inclusive range".
- Verified in SCRUM-6 by service unit tests and a Testcontainers repository test only; no new endpoint, no API contract change, no calculation AC.

Rationale for delivering now rather than deferring: without it, SCRUM-9 would either modify the Holiday module outside its story or query the `holiday` table directly, weakening the SDD §2 module boundary. The method is small and testable in isolation. If the human prefers deferral to SCRUM-9 (alternative), the rest of this design is unchanged and no SDD change is needed either way; the choice is Architect-settled and low-risk, not in the human-decision list.

---

## 8. AC 6 — no retroactive recalculation

No leave-request module, table, or view exists yet (only `leave_type` from SCRUM-5; `leave_request` belongs to SCRUM-9/10/11). AC 6's observable step ("when existing leave requests are viewed") cannot be exercised in SCRUM-6.

**What the Holiday module guarantees in SCRUM-6 (SDD §5, §7):**
- Every holiday write touches only the `holiday` table. `HolidayService` depends only on `HolidayRepository`; it has no dependency on any leave-request repository/service, no event publication, and no recalculation path.
- `leaveDays` is defined by SDD §4 as the persisted count at submission; the SDD's safeguard is that holiday edits never rewrite it. SCRUM-6 delivers no code that could read or modify a stored count.
- The HR-awareness statement in SDD §5 ("HR must be aware that changing the list does not rewrite historical request calculations") is a documented behaviour note, not an API field in v1 (API-only, no UI).

**How it is stated/verified:**
- In SCRUM-6: restate AC 6 as a verifiable invariant — "holiday create, update, and delete change only the holiday list and do not modify or recalculate any leave-day data". Verify structurally by review of `HolidayService` dependencies plus the feature tests in §9 (writes affect only `GET /api/v1/holidays` results and the `holiday` table). No leave-request entity, table, or endpoint is added.
- In SCRUM-9/SCRUM-10: the end-to-end check "existing requests keep their persisted `leaveDays` after a holiday change" is verified once requests exist — SCRUM-9 persists `leaveDays` at submission using the §7 lookup; SCRUM-10 returns the persisted value without recalculation. Record this as a support note on SCRUM-6 (product-analysis finding 7 / OQ-5 option (a)+(b); human decision D7).

---

## 9. Testing strategy

Mirror SCRUM-5's layout, tooling, and behaviour focus (`mvn verify` runs JUnit 5, `@WebMvcTest`, and Testcontainers ITs via the surefire `**/*Test.java` + `**/*IT.java` includes). PostgreSQL Testcontainer image `postgres:17-alpine` (same as SCRUM-5 and `docker-compose.yml`). Existing SCRUM-5 tests remain unchanged and must stay green.

1. **Service unit tests (Mockito)** — `src/test/java/com/leavedesk/holiday/service/HolidayServiceTest.java`
   - list without filter returns all holidays ordered; list with year maps to the inclusive calendar-year range; list with valid year and no holidays returns empty; list maps fields to `HolidayResponse`.
   - create saves the holiday; create with existing date throws `DuplicateHolidayDateException` without saving; create race: unique-constraint violation on `holiday_date_unique` (including wrapped Hibernate `ConstraintViolationException`) translates to `DuplicateHolidayDateException` preserving the cause; a different constraint violation is not translated.
   - update replaces date and name; update keeping its own current date succeeds (no self-conflict, `existsByDateAndIdNot` used); update moving to another holiday's date throws `DuplicateHolidayDateException` and leaves the entity unchanged; update race translates the constraint violation; update with unknown ID throws `HolidayNotFoundException` without saving.
   - delete removes an existing holiday; delete with unknown ID throws `HolidayNotFoundException`.
   - lookup: `findHolidayDatesBetween` returns holiday dates within an inclusive range; empty range returns empty set.
2. **Controller `@WebMvcTest`** — `src/test/java/com/leavedesk/holiday/api/HolidayControllerTest.java` (`@WebMvcTest(HolidayController.class)` + `@Import({SecurityConfig.class, GlobalExceptionHandler.class})`, mocked `HolidayService`, `jwt()` post-processors built through `JwtRoleConverter` like `LeaveTypeControllerTest`):
   - `GET /api/v1/holidays` returns the list for each of EMPLOYEE/MANAGER/HR; empty list is `200 []`; `?year=2026` passes the year; invalid years (`202`, `20261`, `abcd`, `0000` if D3 excludes it) → `400` RFC 7807 for any allowed role; `year=` empty → `400`; no unexpected `Location` header on create.
   - `POST` as HR → `201` with `{id,date,name}` and JSON date format `yyyy-MM-dd`; missing/blank `name`, missing/malformed `date`, malformed JSON → `400` RFC 7807 without calling the service; duplicate date → `409` RFC 7807 with `Holiday date already exists`; other integrity violation → `409` generic; `415` unsupported media type; `406` unsupported `Accept`.
   - `PUT` as HR → `200` with updated body; missing/blank fields → `400`; non-UUID path → `400`; unknown ID → `404` RFC 7807 `Holiday not found`; duplicate date → `409`.
   - `DELETE` as HR → `204` with empty body; unknown ID → `404` RFC 7807; non-UUID → `400`.
   - `500` fallback does not leak exception details (mirrors SCRUM-5).
3. **Security `@WebMvcTest`** — `src/test/java/com/leavedesk/security/api/HolidaySecurityMvcTest.java` (`@WebMvcTest(HolidayController.class)` + `@Import({SecurityConfig.class, GlobalExceptionHandler.class})`):
   - unauthenticated `GET /api/v1/holidays` → `401` + `WWW-Authenticate: Bearer` + RFC 7807, service not invoked.
   - unauthenticated `POST`/`PUT`/`DELETE /api/v1/hr/holidays...` → `401` RFC 7807, service not invoked (list unchanged).
   - `EMPLOYEE` and `MANAGER` `POST`/`PUT`/`DELETE` → `403` RFC 7807 `Access denied`, service not invoked.
   - `HR` allowed on all four endpoints; unlisted holiday paths/methods denied by `anyRequest().denyAll()` (401 unauthenticated / 403 authenticated).
4. **Repository Testcontainers tests** — `src/test/java/com/leavedesk/holiday/repository/HolidayRepositoryTest.java` (`@Testcontainers @DataJpaTest @AutoConfigureTestDatabase(replace = NONE)` with `postgres:17-alpine`, mirroring `LeaveTypeRepositoryTest`):
   - Flyway V3 creates `holiday`; table is empty after migrate (no seed); `leave_type` seed still intact.
   - Unique constraint `holiday_date_unique` rejects a duplicate `date` insert.
   - `findAllByOrderByDateAsc` returns ascending date order; `findByDateBetweenOrderByDateAsc` filters inclusively at year boundaries (Dec 31 / Jan 1), and `existsByDate`/`existsByDateAndIdNot` behave for own vs other holidays.
   - Delete removes the row; unknown ID returns empty.
5. **Service integration race test (Testcontainers)** — `src/test/java/com/leavedesk/holiday/service/HolidayServiceIT.java` mirroring `LeaveTypeServiceIT`: a proxy repository fakes a false pre-check so the real insert races into `holiday_date_unique`; asserts `DuplicateHolidayDateException` with the database `DataIntegrityViolationException` cause (and the same for an update move).
6. **Real-HTTP signed-token tests** — `src/test/java/com/leavedesk/holiday/api/HolidaySignedTokenIT.java` (`@Testcontainers @SpringBootTest(webEnvironment = RANDOM_PORT)`, HS256 tokens signed at test time, runtime-generated key, same pattern as `SignedTokenIT`): all three roles `GET` the list; HR creates, updates, deletes a holiday end-to-end; duplicate create and duplicate move return `409`; invalid payload/year return `400`; `EMPLOYEE`/`MANAGER` writes return `403`; missing/wrong-key tokens return `401` with `application/problem+json`.
7. **Coverage gate** — the existing JaCoCo rule in `pom.xml` already matches `com.leavedesk.*.service.*Service`, so `com.leavedesk.holiday.service.HolidayService` is automatically subject to ≥80% line coverage during `mvn verify`; no `pom.xml` change is required. Target ~100% as in SCRUM-5.

No test uses a real secret; signing keys are generated at test runtime (SCRUM-5 plan decision).

---

## 10. Risks, dependencies, and open questions

### 10.1 Decisions for a human (with proposed default and alternatives)

Each item is a place where the SDD is silent; the proposal follows SCRUM-5 precedent and the SDD's wording. All are cheap to change before implementation; none changes the approved SDD.

| # | Decision | Proposed default | Alternatives / note | Covers |
|---|---|---|---|---|
| **D1** | Success status codes, response bodies, and list ordering | `POST` → `201` + created holiday body, no `Location` header; `PUT` → `200` + updated body; `DELETE` → `204` no body; `GET` → `200` array of `{id, date, name}`; list ordered by `date` ascending. Error conventions follow SCRUM-5 (`400`/`401`/`403`/`404`/`409` RFC 7807). | `DELETE` could be `200` with body; ordering could be left unsorted. | OQ-1 |
| **D2** | `PUT` semantics and unknown IDs | `PUT` is a full replacement requiring both `date` and `name`; re-sending the holiday's own current date is not a conflict; unknown `holidayId` on `PUT` or `DELETE` → `404` RFC 7807 with nothing changed; remove is a hard delete (SDD §4 has no `active` field). | Partial update; idempotent `DELETE` returning `204` for unknown IDs; a rejected move leaves the original unharmed in all variants. | OQ-2, OQ-3 |
| **D3** | Shared "four-digit year" rule and empty-year result | A supplied `year` must match exactly four ASCII digits (`^\d{4}$`); anything else (e.g. `202`, `20261`, `abcd`, empty) → `400` RFC 7807 for any allowed role (EMPLOYEE/MANAGER/HR); a valid year with no holidays → `200 OK` `[]`. Adopt the same rule and wording in SCRUM-7 and SCRUM-8. Repeated `year` parameters are not separately specified in v1. | Also reject `0000` (proleptic year `1`–`9999`); use the same rule in quota/balance stories so behaviour stays aligned. | OQ-4, finding 11 |
| **D4** | Initial holiday data | No seeded holidays (no V4 migration); list starts empty and returns `[]` until HR creates holidays. | SDD §4 names Flyway seed data only for `LeaveType`; client brief gives no dates. Confirm so no default holidays are expected. | OQ-6 |
| **D5** | Restrictions on dates HR may maintain | None beyond uniqueness: past dates, weekend dates, and any year are accepted; duplicate names on different dates are allowed; no year-range restriction. | Add a restriction only if the human wants one — the SDD states none and options like blocking past dates would be a new rule needing SDD alignment. | OQ-7 |
| **D6** | Field formats and validation | `date` required, ISO-8601 calendar date `yyyy-MM-dd`; `name` required, non-blank (`@NotBlank`); no maximum length, no trimming or case normalisation. Applies to both create and update. | Add a length limit (e.g. 255) or name trimming if desired; mirror `name` handling from SCRUM-5 (only `@NotBlank`). | OQ-10 |
| **D7** | AC 6 restatement and verification split | (a) Restate AC 6 as a SCRUM-6-verifiable invariant: holiday changes only alter the holiday list and do not modify or recalculate leave-day data; (b) add a support note that the end-to-end "existing requests keep persisted `leaveDays`" check is verified in SCRUM-9/SCRUM-10. | Drop AC 6 from SCRUM-6 (weaker, loses the HR safeguard in the story); do not add leave-request features to SCRUM-6 in any variant. | OQ-5 |
| **D8** | Security AC coverage and FR-7 traceability note | Refined ACs include a read criterion (unauthenticated `GET /api/v1/holidays` → `401`; EMPLOYEE/MANAGER/HR allowed) and a write criterion (unauthenticated/non-HR on `POST`/`PUT`/`DELETE` → `401`/`403`, RFC 7807, no change). Keep the FR-7 traceability line with a one-line scope note that the leave-day exclusion calculation is delivered and verified in SCRUM-9. | Keep AC 8 write-only (leaves a coverage gap); omit the scope note (misleads readers about where FR-7 is implemented). | OQ-8, OQ-11 |

### 10.2 Settled by the Architect (no human decision needed; grounded in the SDD and prior decisions)

- **Module/package shape** `com.leavedesk.holiday.{api,service,domain,repository}`; constructor injection; records; reuse of `security.api` and `error.api` (SDD §10, stack profile).
- **Schema**: `V3__create_holiday.sql` with `holiday(id UUID PK, date DATE NOT NULL UNIQUE, name VARCHAR NOT NULL)`, named constraint `holiday_date_unique`; no seed; no extra columns/constraints (SDD §4).
- **Error status mapping** for validation/unknown/conflict follows the recorded SCRUM-5 refinement decision (`docs/approvals/SCRUM-5-refinement.md`): `400`/`401`/`403`/`404`/`409`, RFC 7807; adding `HandlerMethodValidationException` to the existing `400` handler is an implementation detail of that decision.
- **Security**: exact matcher rules in §6; `anyRequest().denyAll()` retained.
- **OQ-9**: deliver the minimal internal `findHolidayDatesBetween` lookup now (§7); no user-visible change, no calculation AC. This is an in-process module interface under SDD §2/§3, not a new requirement; if the human prefers, deferring it to SCRUM-9 changes only §4.2(5) and its tests and needs no SDD change.
- **Duplicate-race translation** by constraint name, mirroring SCRUM-5's `LeaveTypeService` pattern.
- **HTTP details** already decided for the project: POST returns no `Location` header, JWT local test tokens with `roles` claim, no committed secrets, commit format `SCRUM-<n>: <imperative summary>`.
- **No pom/config changes** required (dependencies, JaCoCo service rule already cover the new module).

### 10.3 Risks, dependencies, and constraints

- **Human gate before implementation:** D1–D8 (especially D1/D2/D3/D6, which shape the API contract and tests) should be approved before the Story Writer finalises ACs and before implementation. If any D-item is answered differently, only the affected §4/§5 rows and tests change; no SDD change unless the human picks an alternative explicitly listed in §1.2.
- **AC 6 is not end-to-end in SCRUM-6:** depends on D7 and on SCRUM-9/SCRUM-10 for the verified end-to-end check (§8).
- **Docker/PostgreSQL** are required for Testcontainers and the local runtime check (`mvn verify`, `docker compose up -d`), as in SCRUM-5.
- **JWT issuer/claims** remain a client confirmation (SDD §12 item 8); the design uses the existing local test-token mechanism and needs no new configuration.
- **Concurrent duplicate writes** are guarded by the database unique constraint plus service-level pre-check and constraint-name translation; no database trigger is needed. The update path also uses `saveAndFlush` so a race is reported as `409`, not `500`.
- **Year-rule consistency:** the shared rule (D3) must be reused verbatim by SCRUM-7 (quota year) and SCRUM-8 (balance year) so tests and behaviour stay aligned (finding 11).
- **Documentation label oddity** (pre-existing): SDD/PDD are headed "LD-1" while the Jira epic is SCRUM-4; not a SCRUM-6 issue and not changed here.

---

## 11. Product-analysis findings coverage

| Finding | How this design addresses it |
|---|---|
| 1 — ACs 1–3, 5 lack endpoints/roles/methods/payloads | §5.1 fixes exact endpoints, roles, methods, request fields `{date, name}`, response fields `{id, date, name}`; D1 supplies statuses/ordering. |
| 2 — AC 4 lacks status/format/post-failure state | §4.2, §5.3: `409 Conflict` RFC 7807 `Holiday date already exists`; no creation; rejected move leaves existing holiday unchanged; self-date case in D2. |
| 3 — Missing negative cases (invalid payload, unknown ID, no persistence) | §4.2 pre-checks before mutation; §5.3 `400`/`404`; tests in §9.2–9.3. |
| 4 — "Remove" semantics | §4.1/§4.2: hard delete via `DELETE` (SDD §4 has no `active` field); removed holiday disappears from `GET` with and without year; no recalculation. |
| 5 — Year filter and empty case under-specified | §4.1/§5.2: optional filter = calendar year of `date`; D3 chooses year rule, empty-year `200 []`, ordering in D1. |
| 6 — AC 7 mis-attributed / mixed endpoints | §5.2–5.3: write-payload validation (`400`) and invalid `year` on the shared read endpoint (`400` for any allowed role) are separate rules and tests. |
| 7 — AC 6 untestable in SCRUM-6 | §8: structural invariant verified in SCRUM-6 + support note to SCRUM-9/SCRUM-10; D7. |
| 8 — AC 8 missing statuses/roles/read coverage | §6 + §9.3: exact `401`/`403` RFC 7807 outcomes for read and write, service not invoked, list unchanged; D8. |
| 9 — No AC for initial state | §3.2: empty start, no seed; D4. |
| 10 — Module, persistence, lookup boundary for Architect | §2, §3, §4.3, §7 (OQ-9 recommendation). |
| 11 — Keep year rule and error conventions consistent with SCRUM-7/8 | D3 shared year rule; SCRUM-5 error conventions adopted throughout §5.3. |
| 12 — FR-7 traceability scope note | §1.3/§7/D8: SCRUM-6 is the holiday source (data, maintenance, lookup); leave-day exclusion calculation and AC are SCRUM-9. |

### Open-question disposition summary

- **Design-settled by the Architect (SDD-backed, no human decision):** OQ-9 (lookup boundary, recommended deliver), plus module/schema/security/error-mapping details.
- **Needs a human decision:** OQ-1 (D1), OQ-2 and OQ-3 (D2), OQ-4 (D3), OQ-5 (D7), OQ-6 (D4), OQ-7 (D5), OQ-8 (D8), OQ-10 (D6), OQ-11 (D8). Each has a proposed default in §10.1.

---

**Hand-off:** This design is ready for the human gate before the Story Writer refines SCRUM-6. It modifies no existing document, Jira issue, or source file; no SDD change is required if D1–D8 are accepted as proposed.
