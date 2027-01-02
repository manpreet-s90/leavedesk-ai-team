# Product Analysis — SCRUM-6: HR manages the company holiday calendar

**Role:** Product Analyst (`agents/product-analyst.md`)
**Sources (read-only):** Jira `SCRUM-6` (Epic `SCRUM-4`, label `leavedesk`), `docs/sdd.md` (approved at human gate 1, 2026-12-21), `docs/pdd.md`, `docs/client-brief.md`, `docs/approvals/LD-1-sdd-gate.md`, `docs/stories/backlog.md` (story 2 and "Open questions"), `profiles/java-spring.md`, `AGENTS.md`, `docs/approvals/SCRUM-5-refinement.md` (status-code precedent only), and read-only inspection of the repository to confirm what exists today.

---

## 1. Story as it stands in Jira (SCRUM-6)

| Field | Value |
|---|---|
| Key / type | SCRUM-6 / Story |
| Title (summary) | HR manages the company holiday calendar |
| Parent epic | SCRUM-4 — LeaveDesk MVP (To Do) |
| Status | To Do |
| Labels | `leavedesk` |
| Assignee / priority | Unassigned / Medium |
| Comments | None (0 comments; no refinement decisions recorded) |
| Acceptance criteria | 8 (draft) — identical word-for-word to `docs/stories/backlog.md`, story 2 |
| Traceability in description | FR-6, FR-7 (holiday source for working-day exclusion); SDD §3 (Holiday module), §4 (Holiday), §5 (holiday endpoints), §7 (holiday maintenance rules), §8 (security), §11 |
| Out of scope in description | Multiple regional holiday calendars and automatic holiday imports |

**User story (as written):**
> As an HR administrator, I want to maintain a single company holiday calendar, so that leave-day calculations exclude company holidays.

**Draft acceptance criteria (as written):**
1. Given an authenticated HR user, when they add a holiday with a date and name, then the holiday is saved in the company holiday list.
2. Given an authenticated HR user, when they update an existing holiday, then the updated holiday details are saved.
3. Given an authenticated HR user, when they remove a holiday, then it no longer appears in the holiday list.
4. Given a holiday date that already exists, when HR attempts to create a holiday or move another holiday to that date, then the request is rejected with a conflict error.
5. Given an authenticated employee, manager, or HR user, when they view holidays, then they receive the company holiday list; when they provide a calendar year filter, then only holidays for that year are returned.
6. Given a holiday list change, when existing leave requests are viewed, then their previously calculated leave-day counts remain unchanged; the change affects only future leave-day calculations.
7. Given an invalid holiday request (for example missing required fields or an invalid year filter), when HR submits it, then the request is rejected with a validation error.
8. Given an unauthenticated user or a non-HR user, when they attempt to create, update, or delete a holiday, then access is denied.

---

## 2. Problem and intended outcome

- **Problem:** Brightwave manages leave for 400 employees with spreadsheets and email ("a mess"). HR is responsible for the holiday list alongside leave types and yearly quotas, and weekends and holidays must not count as leave days. [Client brief, lines 4–7; PDD §Problem, §Users and roles, FR-6, FR-7]
- **Who is served:** HR configures and maintains the holiday list; employees and managers need to see it; the working-day calculation consumes it so leave-day counts exclude holidays. [PDD §Users and roles; SDD §3; SDD §6 "Apply for leave" flow shows the Leave Request service asking the Holiday service for working days.]
- **Intended outcome of this story:** HR can maintain one company-wide holiday calendar through the API, and holiday changes are the single source that leave-day calculations exclude (FR-6), with the maintenance rules that protect correctness: unique dates are enforced, the list is readable by all authenticated roles with an optional year filter, and changing the list never rewrites persisted leave-day counts on existing requests. [PDD FR-6, FR-7; SDD §4, §5, §7, §11]
- **Success signals stated by the client:** a simple API-only first version in which HR maintains holidays and holidays do not count as leave days; no numeric or analytics targets are stated. [Client brief, lines 7–8; PDD §Out of scope, §Assumptions; SDD §9]

---

## 3. Actors, workflows, constraints

### Actors and their workflows in this story

| Actor (JWT role) | What they do here | Source |
|---|---|---|
| HR (`HR`) | Create, update and delete company holidays via the HR endpoints; reads the holiday list; must be aware that editing the list does not recalculate persisted leave days on existing requests | PDD FR-6, client brief line 6; SDD §5, §7, §8 |
| Employee (`EMPLOYEE`) | Read the company holiday list (optionally filtered by calendar year) | SDD §5 (`GET /api/v1/holidays?year={year}` role list) |
| Manager (`MANAGER`) | Read the company holiday list (optionally filtered by calendar year) | SDD §5 (same endpoint) |
| Leave Request module (future consumer, not built yet) | Uses Holiday data to exclude holidays in working-day calculations | SDD §3 (Holiday module "lookup of company holidays used in working-day calculations"), §7, §6 |
| Unauthenticated caller / non-HR caller | Denied on HR endpoints; unauthenticated calls in general require a valid JWT | SDD §5 (intro), §8 |

**Workflow effect on leave-day calculations:** holidays are maintained through HR endpoints; when an employee later submits a leave request, weekends and configured holidays are excluded from the counted working days (`leaveDays` is persisted at submission). Later holiday edits affect only new submissions; existing requests keep their persisted `leaveDays`. [SDD §3, §4 (LeaveRequest `leaveDays`), §5 (holiday text below the table), §6, §7]

### Confirmed constraints (with source)

| Constraint | Source |
|---|---|
| One company-wide holiday list for v1 (decided at human gate 1) | PDD §Assumptions line "Use one company-wide holiday list…"; SDD §1, §4, §12 item 4; `docs/approvals/LD-1-sdd-gate.md` |
| Holiday model: `id`, `date` (unique), `name`; ER diagram shows `uuid id PK`, `date date UK`, `name` | SDD §4 (Holiday entity row and ER diagram) |
| Endpoints: `GET /api/v1/holidays?year={year}` for EMPLOYEE, MANAGER, HR; `POST /api/v1/hr/holidays`, `PUT /api/v1/hr/holidays/{holidayId}`, `DELETE /api/v1/hr/holidays/{holidayId}` for HR only | SDD §5 (endpoint table) |
| The holiday list accepts an **optional** `year` filter; without it, return all configured holidays; the year, when supplied, must be a four-digit year | SDD §5 (text below the endpoint table) |
| Creating or moving a holiday to an already-used date returns `409 Conflict` | SDD §5; SDD §4 (`date` unique); SDD §7 ("reject duplicate dates") |
| Holiday edits affect new submissions only; persisted `leaveDays` on existing requests are not recalculated; HR must be aware of this | SDD §5, §7 ("do not retroactively recalculate persisted request days") |
| All requests/responses are JSON under `/api/v1`; authenticated calls require a valid JWT; roles are `EMPLOYEE`, `MANAGER`, `HR`; errors are RFC 7807 problem details | SDD §5 (intro); §8; `profiles/java-spring.md` Conventions; ADR 0003 |
| Weekends do not count as leave days; maintained holidays do not count as leave days | PDD §Business rules, FR-7; client brief line 7; SDD §7 |
| API-only v1; no web UI; keep v1 simple for the 400-employee context | PDD §Scope for v1 (delivery constraint), §Out of scope; client brief line 8; SDD §1, §9 |
| Calendar-year framing (year filter) matches the gate-1 decision that quotas use calendar years | SDD §12 item 2; `docs/approvals/LD-1-sdd-gate.md` |
| Out of scope: multiple regional holiday calendars and automatic holiday imports | Jira SCRUM-6 description; `docs/stories/backlog.md` story 2 |
| Nothing in the repo builds holiday persistence or holidays today; SCRUM-5 delivered leave types only (migrations V1/V2 cover `leave_type` and its seed; no holiday table or seed) | Repository inspection (read-only); backlog story 1; SDD §4 |

---

## 4. Confirmed facts vs assumptions vs open questions

### 4.1 Confirmed facts (backed by a source)

- FR-6 ("HR can maintain the holiday list") and the holiday half of FR-7 ("holidays on the maintained holiday list do not count as leave days") are in the approved v1 scope. [PDD §Scope for v1, §Business rules, §Traceability matrix in SDD §11]
- The Holiday module owns "HR maintenance and lookup of company holidays used in working-day calculations". [SDD §3]
- One company-wide holiday list, decided at human gate 1. [SDD §12 item 4; gate approval record]
- Duplicate holiday dates conflict; create or move to an existing date returns `409 Conflict`. [SDD §5, §7]
- `GET /api/v1/holidays` is readable by EMPLOYEE, MANAGER, HR; the year filter is optional and must be a four-digit year when supplied. [SDD §5]
- HR-only endpoints are restricted to the `HR` role. [SDD §8; SDD §5 table]
- Editing the holiday list does not recalculate persisted leave-day counts on existing requests. [SDD §5, §7]
- Localization/import capabilities are out of scope for this story. [Jira SCRUM-6 description; backlog story 2]
- The draft Jira description (story, 8 ACs, traceability, out of scope) matches the backlog draft word for word; no comments or refinement decisions exist yet. [Jira SCRUM-6 read-only; `docs/stories/backlog.md`]

### 4.2 Assumptions (readings proposed here, not confirmed by a decision)

- **A1 — Empty starting state.** No default or seeded holidays exist: SDD §4 defines Flyway bootstrap data only for `LeaveType` (`CASUAL`, `SICK`, `EARNED`), and the repository has no holiday schema or seed. See OQ-6 for confirmation.
- **A2 — No restrictions on which dates HR may maintain.** SDD §4/§5/§7 state no rule about past dates, weekend dates, or a year-bound; the only stated date rule is uniqueness. See OQ-7.
- **A3 — "Remove" means deleting the holiday record.** SDD §5 provides `DELETE /api/v1/hr/holidays/{holidayId}`, SDD §7 says "create/update/delete API", and SDD §4's Holiday entity has no `active` flag (unlike LeaveType). See OQ-2.
- **A4 — Update keeps the same date as a non-conflict.** AC 4 says "move **another** holiday to that date", so a `PUT` that re-sends the holiday's own current date is assumed not to conflict with itself; SDD §5's wording "already-used date" does not explicitly exclude the holiday itself. See OQ-3.
- **A5 — Duplicate names on different dates are allowed.** SDD §4 declares only `date` unique; `name` has no uniqueness rule.
- **A6 — Response body carries `id`, `date`, `name`.** Derived from the SDD §4 Holiday fields. See OQ-1.
- **A7 — Error status conventions.** The SDD fixes `409 Conflict` for duplicate dates and otherwise requires RFC 7807 problem details without fixing numbers for validation, not-found, or authorization failures. A prior human decision for SCRUM-5 set: validation → `400 Bad Request`, unknown resource → `404 Not Found`, unauthenticated → `401 Unauthorized`, authenticated wrong role → `403 Forbidden`, duplicate → `409 Conflict`. Proposing the same conventions for holidays is an assumption until confirmed. See OQ-1.
- **A8 — "For that year" means the calendar year of the holiday's `date`**, and `GET` on a valid year with no holidays returns `200 OK` with an empty list. Derived from SDD §4 (`date` field) and SDD §5 (year filter), not explicitly stated. See OQ-4.
- **A9 — AC 6 covers create, update and delete.** "A holiday list change" is assumed to mean any of the three maintenance operations. See OQ-5.

### 4.3 Open questions (need a human/analyst decision before refinement is final)

| # | Question | Why it matters / evidence | Suggested direction (not a decision) |
|---|---|---|---|
| **OQ-1** | **Success status codes and response shapes for the holiday endpoints are not fixed by the SDD.** What does `POST /api/v1/hr/holidays` return (status and body), what does `PUT` return, what does `DELETE` return (`204` with no body vs `200` with body), what does `GET /api/v1/holidays` return per item, and is list ordering fixed? | SDD §5 fixes only `409 Conflict` for duplicates and the general RFC 7807 error rule; SDD §6 shows `201 Created` only for creating a leave request; SDD §5 fixes ordering only for the manager list. SCRUM-5 implementation precedent exists (POST → 201 with resource, PUT → 200 with resource, GET → 200 list, errors as RFC 7807 problems) and may be adopted for consistency. | Follow the SCRUM-5 conventions: POST → `201 Created` returning the created holiday, PUT → `200 OK` returning the updated holiday, GET → `200 OK` returning a list of `{id, date, name}`, errors as RFC 7807 problem details. Confirm the `DELETE` success status and whether list ordering is specified (or left unspecified). |
| **OQ-2** | **What does "remove a holiday" mean, and what happens when it is removed?** Hard delete vs any soft-delete/active-flag option; what is returned for an unknown or already-deleted `holidayId`; does removing a holiday that past requests spanned have any effect on those requests? | SDD §4 Holiday has no `active` flag; SDD §4 LeaveType (which does have one) is explicitly "not deleted"; SDD §5 exposes `DELETE`; SDD §7 says "create/update/delete API"; SDD §5/§7 say persisted request days are not recalculated. SDD does not state a not-found status for an unknown holiday on PUT/DELETE. | Confirm hard delete of the holiday record via `DELETE /api/v1/hr/holidays/{holidayId}`; AC 3 then asserts the holiday is gone from subsequent `GET` responses and that existing requests' persisted leave-day counts are unchanged. Confirm `404 Not Found` (RFC 7807) for an unknown `holidayId` on PUT/DELETE, following the SCRUM-5 precedent, or state that delete is idempotent. |
| **OQ-3** | **Update semantics for `PUT /api/v1/hr/holidays/{holidayId}`:** is it a full replacement requiring both `date` and `name` (missing field → validation error), or a partial update (rename only / date move only)? And does re-sending the holiday's own current date count as a conflict? | SDD §5 says "Creating or moving a holiday to an already-used date returns `409 Conflict`" without excluding the holiday's own date; AC 4 says "move **another** holiday to that date". SDD §4 fixes only that `date` and `name` exist. SDD §5 describes a partial-update style only for leave types (name/active), not for holidays. | Confirm `PUT` requires both `date` and `name` (full representation per SDD §4 fields) and that a `PUT` keeping its own current date is accepted (no self-conflict). Confirm an unknown `holidayId` returns `404 Not Found` (RFC 7807). |
| **OQ-4** | **What exactly is an "invalid year filter" (AC 7), and who can trigger it?** Which values are invalid (`202`, `20261`, `abcd`, `0000`, `10000`, empty, repeated parameter)? What status is returned? Does a valid year with no holidays return `200 OK` with an empty list? Also, AC 7 says "when HR submits it", but the year filter sits on `GET /api/v1/holidays`, which is open to EMPLOYEE, MANAGER and HR. | SDD §5 states only "The year, when supplied, must be a four-digit year." The same wording governs the balance endpoint (SDD §5) and quota endpoints, so the rule should be consistent across SCRUM-6/7/8. Valid-year, no-data behaviour is not stated for holidays (the balance endpoint's zero-entry `200` rule is analogous but not stated for lists). | Define one shared rule for all stories: reject a supplied `year` unless it is exactly four digits (optionally a valid proleptic year), returning `400 Bad Request` with RFC 7807 problem details for any of the roles allowed to call the endpoint; return `200 OK` with an empty list for a valid year with no holidays. Adopt the shared rule in SCRUM-7/8 wording too. |
| **OQ-5** | **AC 6 cannot be demonstrated end-to-end in SCRUM-6 as written**, because the Leave Request module does not exist yet: only leave types were built in SCRUM-5, and leave requests are owned by SCRUM-9 (submit), SCRUM-10 (view) and SCRUM-11 (decide). AC 6 asks "when existing leave requests are viewed, then their previously calculated leave-day counts remain unchanged". What should the refined AC be? | Repository has no leave-request code, schema or endpoints; SDD §4 defines `leaveDays` as "the persisted whole working-day count at submission" and SDD §5/§7 say holiday edits do not recalculate persisted days. The behaviour is therefore an SDD-backed invariant, but the observable "view leave requests" step belongs to SCRUM-10. | Choose one: (a) keep the rule as a verifiable SCRUM-6 statement — holiday create/update/delete changes only the holiday list and does not modify or recalculate any leave-day data; (b) also record a support note that the end-to-end "unchanged counts on existing requests" check is verified in SCRUM-9/SCRUM-10 when requests exist; or (c) drop AC 6 from SCRUM-6. Recommended direction: (a) plus (b). Do not add a leave-request view to SCRUM-6. |
| **OQ-6** | **Do any default or seeded holidays exist?** AC 5 assumes a "company holiday list" exists to return. The client brief gives no holiday dates. | SDD §4 specifies Flyway bootstrap data for `LeaveType` only; nothing is stated for Holiday. The repository has no holiday schema or seed data (migrations V1/V2 cover leave types only). | Confirm the holiday list starts empty (no bootstrap data) and is returned as an empty list until HR adds holidays. Do not derive default holidays from the brief, which contains none. |
| **OQ-7** | **Are there restrictions on which dates HR may add, edit, or delete?** For example, blocking past dates, blocking changes to dates already used in existing requests, or restricting dates to a single year. | SDD §4/§5/§7 state no such rule; the only stated date rule is uniqueness. SDD §5 instead tells HR to be aware that changes do not rewrite historical calculations. Holidays falling on a weekend are likewise not prohibited. | Confirm no additional restriction is required for v1 (the SDD's stated safeguard is the no-recalculation rule plus HR awareness), or specify the restriction the human wants. Do not invent one during refinement. |
| **OQ-8** | **Authorization AC coverage gap:** AC 8 covers create/update/delete denial only. Does an unauthenticated `GET /api/v1/holidays` also get denied, and how? Also AC 5 does not state the denial cases for the read endpoint. | SDD §5: "Authenticated calls require a valid JWT"; the `GET /api/v1/holidays` row allows EMPLOYEE, MANAGER, HR; SDD §8 restricts HR-only configuration endpoints to HR. SCRUM-5 precedent: unauthenticated → `401 Unauthorized`, authenticated wrong role → `403 Forbidden`, both RFC 7807. | Confirm the refined AC set includes a read-access criterion: unauthenticated `GET /api/v1/holidays` is denied with `401 Unauthorized` (RFC 7807); EMPLOYEE, MANAGER or HR receive the list; and HR-only writes are denied with `401`/`403` plus RFC 7807 with no change to the list (per OQ-1/A7 status conventions). |
| **OQ-9** | **Does SCRUM-6 deliver the in-process holiday lookup that working-day calculation will use, or is that designed when SCRUM-9 is planned?** | SDD §3 assigns the Holiday module "maintenance and lookup of company holidays used in working-day calculations"; SDD §7 places holiday exclusion in the Leave Request working-day calculator using Holiday module data; SDD §2 says cross-module workflows use explicit in-process service interfaces. SDD §5's holiday endpoints are maintenance and list reads only. | Decide whether a Holiday service lookup (e.g. the dates or holiday membership for a date range) is delivered as an internal interface in SCRUM-6 for later use by SCRUM-9, or deferred to SCRUM-9's plan. Either way it should not add user-visible endpoints or calculation ACs to SCRUM-6 beyond SDD §5. |
| **OQ-10** | **Validation details for `date` and `name`:** what date format is accepted (`yyyy-MM-dd`?), is `name` required and non-blank, and is there any length limit? | SDD §4 fixes the fields but not formats or limits. Prior story refinement set project-specific validation rules for leave-type `code` only after a human decision (SCRUM-5 refinement/plan decisions), so holiday field rules should be decided rather than invented. | Confirm ISO-8601 calendar date format and a required, non-blank `name`, with no length limit unless the human sets one. Confirm that `name` is required on create and on update under whichever update style OQ-3 selects. |
| **OQ-11** | **Scope confirmation for FR-7 in this story:** SCRUM-6's Jira traceability cites "FR-7 (holiday source for working-day exclusion)" and the backlog coverage table maps FR-7 to both SCRUM-6 and SCRUM-9. Does SCRUM-6 stop at being the holiday source, with the actual exclusion in the leave-day calculator delivered by SCRUM-9? | Backlog story 5 (SCRUM-9) AC2 holds "when leave days are calculated, then weekends and company holidays are excluded"; SDD §7 places the calculation in the Leave Request domain service; SDD §11 traces FR-7 to "applied during `POST /api/v1/leave-requests`". | Confirm SCRUM-6 delivers the holiday data and maintenance only, with the leave-day exclusion calculation and its AC in SCRUM-9; keep the FR-7 traceability line with a short scope note when the ACs are refined. |

---

## 5. Findings for the Architect and Story Writer

1. **ACs 1–3, 5 do not name endpoints, roles, HTTP methods or payloads.** "Add", "update", "remove" and "view" map to specific endpoints in the SDD endpoint table: `POST /api/v1/hr/holidays`, `PUT /api/v1/hr/holidays/{holidayId}`, `DELETE /api/v1/hr/holidays/{holidayId}` (HR only) and `GET /api/v1/holidays?year={year}` (EMPLOYEE, MANAGER, HR). Evidence: SDD §5 table; SDD §4 Holiday fields (`id`, `date`, `name`). Proposed direction: rewrite each AC with the exact endpoint, role, request fields `{date, name}` and response fields `{id, date, name}`, leaving success status codes and list ordering to the OQ-1 decision.

2. **AC 4 is only partly specific: "conflict error" has no status, error format, or post-failure state.** Evidence: SDD §5 "Creating or moving a holiday to an already-used date returns `409 Conflict`", SDD §4 `date` unique, SDD §5/§7 RFC 7807 problem details. Proposed direction: require `409 Conflict` with RFC 7807 problem details, state that no holiday is created and a rejected move leaves the existing holiday unchanged, and cover both the create path and the move path. Also record the OQ-3 answer for a `PUT` that keeps its own current date.

3. **ACs 2, 3 and 7 omit negative cases that the SDD requires.** There is no AC for a missing/invalid `date` or `name` on `POST` or `PUT`, no AC for an unknown `holidayId` on `PUT` or `DELETE`, and no explicit "no persistence on rejection" statement. Evidence: SDD §5 (RFC 7807 validation and domain errors), SDD §7 ("invalid requests return RFC 7807 validation problems without persistence"). Proposed direction: add an invalid-payload AC for create and update (`400 Bad Request` + RFC 7807, per SCRUM-5 precedent and OQ-1) and an unknown-`holidayId` AC for `PUT`/`DELETE` (`404 Not Found` + RFC 7807 per OQ-2/OQ-3), with no record created or changed.

4. **AC 3 does not define what "remove" does to the record or to calculations.** Evidence: SDD §4 Holiday has no `active` field (unlike LeaveType, whose story AC9 forbids deletion), SDD §5 exposes `DELETE`, SDD §7 says "create/update/delete API", and SDD §5/§7 state no recalculation of persisted request days. Proposed direction: state the operation as `DELETE /api/v1/hr/holidays/{holidayId}` following the OQ-2 decision, state that the holiday no longer appears in `GET /api/v1/holidays` (with and without a year filter), and state that no existing leave-day count is recalculated. Do not add a deactivation-style option unless a human decides one (the SDD does not define an `active` field for holidays).

5. **AC 5 under-specifies the year filter and the empty case.** Evidence: SDD §5 "The holiday list accepts an optional `year` filter; without it, return all configured holidays"; "for that year" is read as the calendar year of the holiday's `date`; a valid year with no matching holidays has no stated behaviour. Proposed direction: in the refined AC, state that the filter is optional, scope it to the calendar year of the holiday `date`, and follow the OQ-4 decision for the empty-year response (`200 OK` with an empty list suggested) and list ordering (OQ-1). AC 5's actors already match the SDD role list.

6. **AC 7 mis-attributes the invalid-year-filter case to HR and mixes two different endpoints.** "When HR submits it" fits the write payload case but not the year filter on `GET /api/v1/holidays`, which is available to EMPLOYEE, MANAGER and HR (SDD §5). The AC also has no status code or problem-detail format. Evidence: SDD §5 endpoint table and year-filter text; SDD §7 validation-problem rule; `profiles/java-spring.md` global RFC 7807 handling. Proposed direction: split AC 7 into (a) invalid holiday create/update payload by HR → `400 Bad Request` + RFC 7807, and (b) invalid year filter on the shared read endpoint → `400 Bad Request` + RFC 7807 for any allowed role; take the exact year rule from OQ-4 and apply it consistently with SCRUM-7/SCRUM-8 (finding 11).

7. **AC 6 is currently untestable in this story.** Only leave types exist from SCRUM-5; there is no leave-request module, schema or endpoint yet (owned by SCRUM-9/10/11), so "when existing leave requests are viewed" cannot be exercised. Evidence: repository inspection (migrations V1/V2 cover leave types only; no leave-request code); SDD §4 (`leaveDays` persisted at submission); SDD §5/§7 (no retroactive recalculation); backlog stories 5–7. Proposed direction: per the OQ-5 human decision, restate AC 6 as a verifiable SCRUM-6 statement — holiday changes only alter the holiday list and do not modify or recalculate any leave-day data — and record the end-to-end unchanged-count check as covered by SCRUM-9/SCRUM-10. Do not add leave-request features to SCRUM-6.

8. **AC 8 lacks status codes, error format, the unauthenticated/unauthorised distinction, and coverage of the read endpoint.** Evidence: SDD §5 (authenticated calls require a valid JWT; JWT roles; RFC 7807), SDD §8 ("HR-only configuration endpoints are restricted to `HR`"; role authorization from JWTs), ADR 0003, and the SCRUM-5 refined-AC precedent (unauthenticated `401 Unauthorized`, authenticated wrong role `403 Forbidden`, RFC 7807, no change on denial). Proposed direction: replace AC 8 with two criteria following the OQ-1/OQ-8 decisions: (a) unauthenticated caller on `GET /api/v1/holidays` is denied with `401 Unauthorized` + RFC 7807 while EMPLOYEE/MANAGER/HR are allowed; (b) unauthenticated or non-HR caller on `POST`/`PUT`/`DELETE /api/v1/hr/holidays…` is denied with `401`/`403` + RFC 7807 and the holiday list is unchanged; authorization is enforced from JWT roles.

9. **No AC describes the initial state of the company holiday list.** AC 5 presumes a list exists; nothing seeds holidays and the client brief supplies no dates. Evidence: SDD §4 bootstraps only `LeaveType`; repository has no holiday schema or seed; SDD §11 maps FR-6 to the HR endpoints only. Proposed direction: per OQ-6, state that the list starts empty and `GET /api/v1/holidays` returns an empty list until HR creates holidays; do not invent default holidays.

10. **For the Architect — module shape, persistence and lookup boundary.** Evidence: SDD §2 (modular monolith, in-process application-service interfaces), §3 (Holiday module owns HR maintenance and lookup), §4 (Holiday `id`/`date`/`name`; ER diagram shows UUID pk and unique date), §10 (Flyway migrations owned by the module; service/controller/repository testing rules), `profiles/java-spring.md` (base package `com.leavedesk.<module>` with `api`, `service`, `domain`, `repository`; constructor injection; Java record DTOs; Jakarta Bean Validation; global RFC 7807 handling — a shared `GlobalExceptionHandler` pattern already exists from SCRUM-5), ADR 0002. Proposed direction: plan a Holiday module under the project's package layout, a Flyway migration creating the holiday table with a unique constraint on `date` (SDD §4), UUID identifiers consistent with existing entities, reuse of the shared RFC 7807 error handling and security configuration, and a decision under OQ-9 on whether SCRUM-6 exposes the internal holiday lookup that the Leave Request calculator will call in SCRUM-9 (SDD §3, §7). These are architectural choices the SDD points to, not new user requirements.

11. **For the Architect and Story Writer — keep the year rule and error conventions consistent with sibling stories.** The holiday year filter, quota year and balance year all use the same SDD sentence ("must be a four-digit year"), and SCRUM-7 AC4 and SCRUM-8 AC4 already reject invalid four-digit years. Evidence: SDD §5 (balance year text, holiday year text, quota validation text); backlog SCRUM-7 AC4, SCRUM-8 AC4. Proposed direction: record the OQ-4 answer once as a shared rule and use the same validation wording and status conventions (OQ-1) in SCRUM-6, SCRUM-7 and SCRUM-8 so tests and behaviour stay aligned.

12. **Traceability note to carry into the refined story.** FR-7 is delivered jointly: SCRUM-6 is the holiday source; the working-day calculation that excludes holidays is implemented and verified in SCRUM-9 (backlog story 5 AC2; SDD §7, §11; SDD §6 "Apply for leave" flow calls the Holiday service). Proposed direction: keep the existing Jira traceability line and add a one-line scope note that the exclusion calculation lives in SCRUM-9, per the OQ-11 confirmation. (Documentation oddity carried from the SCRUM-5 analysis: `docs/sdd.md` and `docs/pdd.md` still label discovery as "LD-1" while the Jira epic is SCRUM-4; this is a pre-existing doc label inconsistency, not a SCRUM-6 scope issue, and the SCRUM-6 traceability references are consistent with the backlog.)

---

**Hand-off:** These findings and the 11 open questions are for the Architect and Story Writer. Open questions OQ-1 to OQ-11 include behaviour and scope decisions that must be resolved by a human/analyst before the acceptance criteria are finalised; nothing in this analysis changes the approved SDD, PDD, backlog or Jira story.
