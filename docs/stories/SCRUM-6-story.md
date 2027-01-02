# Refined Story — SCRUM-6: HR manages the company holiday calendar

> **Approved refined Jira description — approved by the human on 2027-01-01 and applied to Jira the same day.** The human accepted D1–D8 exactly as proposed in [SCRUM-6-design.md](./SCRUM-6-design.md) §10.1, accepted the wording fixes F5a, F12 and F11, and approved this refined story for SCRUM-6 in Jira — see [SCRUM-6-decisions.md](../approvals/SCRUM-6-decisions.md). On 2027-01-01 the Story Writer applied this refined story to Jira SCRUM-6 in place of the 8 draft acceptance criteria (17 refined ACs) and set the issue status from To Do to In Progress; the Jira description was read back and matched this file. Jira comments are still none.

| Field | Value |
|---|---|
| Key | SCRUM-6 |
| Summary | HR manages the company holiday calendar |
| Issue type | Story |
| Parent epic | SCRUM-4 — LeaveDesk MVP (Epic, To Do) |
| Labels | `leavedesk` |
| Status | In Progress (set in Jira on 2027-01-01) |
| Priority / Assignee | Medium / Unassigned |
| Acceptance criteria | 17 refined (below), applied to Jira on 2027-01-01 in place of the 8 draft acceptance criteria |
| Comments | None in Jira |
| Source inputs | `docs/sdd.md` (approved at human gate 1, 2026-12-21 — unchanged), `docs/pdd.md`, `docs/stories/SCRUM-6-product-analysis.md`, `docs/stories/SCRUM-6-design.md`, `docs/approvals/SCRUM-5-refinement.md` (error-status precedent), `docs/approvals/SCRUM-6-decisions.md` (human decisions, 2027-01-01), `docs/approvals/LD-1-sdd-gate.md` |

---

## User story

As an HR administrator, I want to maintain a single company holiday calendar, so that leave-day calculations exclude company holidays.

---

## Acceptance criteria (refined)

Only behaviour defined in the approved SDD, PDD, and gate-1 record is included, refined by the decisions D1–D8 taken by the human on 2027-01-01 (`docs/approvals/SCRUM-6-decisions.md`; full table in `docs/stories/SCRUM-6-design.md` §10.1, dependency table below). Every error response returns RFC 7807 problem details (`application/problem+json`): validation errors → `400 Bad Request`, unknown holiday → `404 Not Found` (D2), unauthenticated → `401 Unauthorized`, authenticated but wrong role → `403 Forbidden`, duplicate holiday date → `409 Conflict` (status conventions as decided for SCRUM-5 in `docs/approvals/SCRUM-5-refinement.md`). All holiday endpoints are JSON under `/api/v1` and require a valid JWT.

1. Given an authenticated `HR` user, when they submit `POST /api/v1/hr/holidays` with a `date` and a `name`, then the request succeeds with `201 Created`, the response body contains the created holiday with `id`, `date`, and `name` matching the submitted values, and the holiday appears in subsequent `GET /api/v1/holidays` responses.
2. Given a holiday already exists on a date, when an authenticated `HR` user submits `POST /api/v1/hr/holidays` with that same `date`, then the request is rejected with `409 Conflict` and RFC 7807 problem details, and no holiday is created and the existing holiday is unchanged.
3. Given an existing holiday and an authenticated `HR` user, when they submit `PUT /api/v1/hr/holidays/{holidayId}` with an updated `date` and `name`, then the request succeeds with `200 OK`, the response body contains that holiday's `id` with the updated `date` and `name`, and later `GET /api/v1/holidays` responses return the updated details.
4. Given an existing holiday and an authenticated `HR` user, when they submit `PUT /api/v1/hr/holidays/{holidayId}` with that holiday's own current `date` and a different `name`, then the request succeeds with `200 OK` and the holiday is updated; re-sending a holiday's own current date is not a duplicate-date conflict.
5. Given two holidays exist and an authenticated `HR` user, when they submit `PUT /api/v1/hr/holidays/{holidayId}` for one holiday with a `date` that the other holiday already uses, then the request is rejected with `409 Conflict` and RFC 7807 problem details, and the holiday being moved keeps its original `date` and `name`.
6. Given an authenticated `HR` user, when they submit `POST /api/v1/hr/holidays` or `PUT /api/v1/hr/holidays/{holidayId}` with a missing or malformed `date`, a missing or blank `name`, or an invalid request body, then the request is rejected with `400 Bad Request` and RFC 7807 problem details, and no holiday is created or changed. A `date` is an ISO-8601 calendar date (`yyyy-MM-dd`); `name` is required and non-blank; no length limit and no trimming or case normalisation is applied.
7. Given no holiday exists for the requested `holidayId` (never created, or already deleted), when an authenticated `HR` user submits `PUT /api/v1/hr/holidays/{holidayId}` or `DELETE /api/v1/hr/holidays/{holidayId}`, then the request is rejected with `404 Not Found` and RFC 7807 problem details, and no holiday is created, changed, or deleted.
8. Given an existing holiday and an authenticated `HR` user, when they submit `DELETE /api/v1/hr/holidays/{holidayId}`, then the request succeeds with `204 No Content` and no response body, and the holiday is removed from the company holiday list: it no longer appears in `GET /api/v1/holidays` or in `GET /api/v1/holidays?year={year}` for its year. Removal deletes the holiday record; there is no deactivation or `active` state for holidays.
9. Given configured holidays and an authenticated `EMPLOYEE`, `MANAGER`, or `HR` user, when they call `GET /api/v1/holidays` without a `year`, then the response is `200 OK` with a JSON array containing every configured holiday as `{id, date, name}`, ordered by `date` ascending.
10. Given configured holidays in more than one calendar year and an authenticated `EMPLOYEE`, `MANAGER`, or `HR` user, when they call `GET /api/v1/holidays?year={year}` with a four-digit year, then the response is `200 OK` and contains only the holidays whose `date` falls in that calendar year, ordered by `date` ascending; a valid four-digit year with no holidays returns `200 OK` with an empty array.
11. Given an authenticated `EMPLOYEE`, `MANAGER`, or `HR` user, when they call `GET /api/v1/holidays` with a `year` that is not a four-digit year (for example `202`, `20261`, `abcd`, or an empty `year=`), then the request is rejected with `400 Bad Request` and RFC 7807 problem details, and no holiday data is returned.
12. Given a system with no holidays configured, when an authenticated `EMPLOYEE`, `MANAGER`, or `HR` user calls `GET /api/v1/holidays`, then the response is `200 OK` with an empty array; no default or seeded holidays are provided.
13. Given an authenticated `HR` user, when they create or update a holiday with a past date, a weekend date, any four-digit year, or a `name` already used by a holiday on a different date, then the request is accepted; the only date rule is uniqueness.
14. Given a configured holiday list, when an authenticated `HR` user creates, updates, or deletes a holiday, then the change alters only the company holiday list and affects only future leave-day calculations: no stored leave-day count on any leave request is modified or recalculated. **Support note (verification split):** the end-to-end check that existing leave requests keep their persisted leave-day counts after a holiday change is verified in SCRUM-9 and SCRUM-10, where leave requests and their views exist; this story adds no leave-request feature.
15. Given an unauthenticated caller, when they call `GET /api/v1/holidays`, then access is denied with `401 Unauthorized` and RFC 7807 problem details and no holiday data is returned; when an authenticated `EMPLOYEE`, `MANAGER`, or `HR` user calls `GET /api/v1/holidays`, then they receive the company holiday list.
16. Given an unauthenticated caller or an authenticated user whose JWT roles do not include `HR` (for example `EMPLOYEE` or `MANAGER`), when they attempt `POST /api/v1/hr/holidays`, `PUT /api/v1/hr/holidays/{holidayId}`, or `DELETE /api/v1/hr/holidays/{holidayId}`, then access is denied with `401 Unauthorized` or `403 Forbidden` respectively plus RFC 7807 problem details, and the holiday list is unchanged; authorization is enforced from the JWT roles.
17. Given the holiday capability delivered by this story, when the exposed API is inspected, then only the four holiday endpoints in SDD §5 are implemented — `GET /api/v1/holidays?year={year}`, `POST /api/v1/hr/holidays`, `PUT /api/v1/hr/holidays/{holidayId}`, `DELETE /api/v1/hr/holidays/{holidayId}` — no other holiday path or method returns holiday data, and no leave-request behaviour is added.

---

## Decision dependency table (D1–D8, decided 2027-01-01)

Each row shows which refined ACs (or wording inside them) depend on a decision from `docs/stories/SCRUM-6-design.md` §10.1. All eight decisions D1–D8 were accepted exactly as proposed by the human on 2027-01-01 (`docs/approvals/SCRUM-6-decisions.md`), so the "chosen option" column is the approved wording; the last column records the alternatives that were not chosen and is kept for traceability only. Rows marked "SDD-fixed" do not depend on any D decision. The error-status conventions (400/401/403/404/409, RFC 7807) are already decided for SCRUM-5 and were not a pending decision.

| Refined AC | Wording that depends on a decision | Decision (decided 2027-01-01) | Chosen option (accepted as proposed) | Alternative not chosen |
|---|---|---|---|---|
| AC 1 | `201 Created` with the created holiday body; response fields `{id, date, name}` | **D1** | `201 Created` + created holiday body, no `Location` header | If the convention changes to `200 OK` on create, AC 1 states `200 OK`; fields and `201`→status wording are the only change |
| AC 2 | none beyond the settled error conventions | SDD-fixed (§5, §4 unique `date`, §7) | `409 Conflict` + RFC 7807, nothing created/changed | n/a |
| AC 3 | `200 OK` with the updated holiday body | **D1** | `200 OK` + updated holiday body | If update success is reported differently, only the status in AC 3 changes |
| AC 4 | Update keeping its own current date is accepted (no self-conflict) | **D2** | Self-date update succeeds; `PUT` is a full replacement | If `PUT` became a partial update, AC 4 rewrites to "renaming without moving the date succeeds"; the self-date rule itself is unchanged |
| AC 5 | Rejected move leaves the moving holiday unchanged; `409 Conflict` | **D2** (rule), SDD-fixed (`409`) | Rejected move leaves original `date` and `name` | All offered D2 alternatives still leave the original holiday unharmed, so AC 5 wording does not change |
| AC 6 | `date` format `yyyy-MM-dd`; `name` required, non-blank; no length limit or normalisation | **D6** | ISO-8601 `yyyy-MM-dd`; `name` required and non-blank; no length limit or normalisation; on create and update | If a length limit or `name` trimming is chosen, AC 6 adds that rule (for example "a `name` longer than N characters is rejected") |
| AC 7 | Unknown `holidayId` on `PUT` and `DELETE` → `404 Not Found` | **D2** | `404 Not Found` RFC 7807, nothing changed or deleted | If an idempotent `DELETE` is chosen, AC 7 covers `PUT` only and states that `DELETE` of an unknown or already-deleted `holidayId` returns `204 No Content` |
| AC 8 | `204 No Content` with no body; removal deletes the record (no deactivation) | **D1**, **D2** | `204 No Content`; hard delete | If `DELETE` returns a body, AC 8 states `200 OK` with that body. A soft-delete/`active` option would be an SDD change and is not offered by the design — it would require re-approval before use |
| AC 9 | Response shape `{id, date, name}`; ordering by `date` ascending | **D1** | Array of `{id, date, name}`, ordered by `date` ascending | If ordering is left unspecified, drop "ordered by `date` ascending" from AC 9 |
| AC 10 | Valid year with no holidays returns `200 OK` with an empty array; filtered results ordered by `date` ascending (F5a) | **D3** (empty year), **D1** (ordering) | `200 OK` `[]`; year-filtered list ordered by `date` ascending | If a different empty-year behaviour is chosen, AC 10 states it (no alternative is offered in the design) |
| AC 11 | Four-digit year rule and the invalid examples | **D3** | Supplied `year` must match exactly four ASCII digits; anything else → `400` RFC 7807 for any allowed role; empty `year=` invalid; `0000` is a valid four-digit year and returns `200 OK` `[]` (not an invalid example in AC 11) | If `0000` is also rejected, add `0000` to the invalid examples and state the accepted range (for example years `0001`–`9999`) — not chosen |
| AC 12 | Holiday list starts empty, no default or seeded holidays | **D4** | No seeded holidays; `200 OK` `[]` until HR creates holidays | If the human wants seeded holidays, they must supply the dates; AC 12 is replaced and the list content changes |
| AC 13 | No restrictions on dates or duplicate names | **D5** | Past dates, weekend dates, any year accepted; duplicate names on other dates allowed | If a restriction is chosen (for example blocking past dates), AC 13 is replaced with that rule and needs SDD alignment before implementation |
| AC 14 | Restated as a SCRUM-6 invariant plus the SCRUM-9/SCRUM-10 support note | **D7** | Invariant + support note | If AC 6 is dropped instead, AC 14 is removed and the HR-awareness note moves to a Jira comment only |
| AC 15 | Unauthenticated read denied with `401`; all three roles may read | **D8** | `401 Unauthorized` RFC 7807 + EMPLOYEE/MANAGER/HR allowed | If read-denial coverage is not added, AC 15 is removed (the design flags this as a coverage gap) |
| AC 16 | Unauthenticated/non-HR writes denied with `401`/`403`, list unchanged, JWT roles | **D8** | `401`/`403` RFC 7807, no change, JWT role enforcement | If AC 8 stays write-only as drafted, the wording changes only in AC numbering; the `401`/`403` split follows the settled conventions |
| AC 17 | none | SDD-fixed (§5 endpoint table is closed) | Only the four SDD §5 holiday endpoints | n/a |
| Traceability | FR-7 scope note that the leave-day exclusion calculation is delivered and verified in SCRUM-9 | **D8** | Scope note kept on the FR-7 line | If the note is omitted, readers may misread SCRUM-6 as implementing the exclusion calculation |

---

## Traceability

FR-6, FR-7 (holiday source for working-day exclusion); SDD §3 (Holiday module), §4 (Holiday), §5 (holiday endpoints), §7 (holiday maintenance rules), §8 (security), §11.

**FR-7 scope note:** SCRUM-6 delivers the company holiday data and its HR maintenance only; the working-day calculation that excludes company holidays from leave-day counts is implemented and verified in SCRUM-9 (`POST /api/v1/leave-requests`), using this holiday data.

---

## Out of scope

- Multiple regional holiday calendars and automatic holiday imports. *(existing)*
- Leave-request features: submitting, viewing, or deciding leave requests, leave-day calculation, and any recalculation of stored leave-day counts (delivered in SCRUM-9, SCRUM-10, SCRUM-11).
- Default or seeded holiday data of any kind.
- Any holiday endpoint, response field, or date restriction beyond SDD §4/§5 — for example a single-holiday read endpoint, a holiday deactivation/`active` state, blocking past or weekend dates, or a `name` length limit.
- Leave quotas and balances (SCRUM-7, SCRUM-8) and any change to existing leave-type behaviour.

---

## Human decisions (2027-01-01)

The human approved the refined story on 2027-01-01. The full record is [SCRUM-6-decisions.md](../approvals/SCRUM-6-decisions.md).

- **D1–D8 accepted exactly as proposed** — status codes, bodies and ordering (D1); full-replacement `PUT`, self-date not a conflict, `404` for an unknown `holidayId`, hard delete (D2); the four-digit year rule with reuse in SCRUM-7 and SCRUM-8 (D3); no seeded holidays (D4); no date restrictions (D5); `date` as ISO `yyyy-MM-dd` and a required non-blank `name` with no length limit or normalisation (D6); the invariant restatement and the SCRUM-9/SCRUM-10 verification split (D7); the read/write security criteria and the FR-7 scope note (D8).
- **`year=0000`** — accepted as a valid four-digit year: `GET /api/v1/holidays?year=0000` returns `200 OK` `[]`. It is not added to AC 11's invalid examples.
- **Repeated `year` query parameters** — left unspecified for v1; no extra rule.
- **Cross-story year rule** — the same four-digit-year rule and wording is adopted for SCRUM-7 (quota year) and SCRUM-8 (balance year); recorded here only, with no change to those Jira issues by SCRUM-6.
- **Wording fixes applied** — F5a: AC 10 adds "ordered by `date` ascending". F12: AC 17 now reads "…then only the four holiday endpoints in SDD §5 are implemented — … — no other holiday path or method returns holiday data, and no leave-request behaviour is added". F11: the intro paragraph now marks unknown holiday → `404 Not Found` as D2. The 17 acceptance criteria are otherwise unchanged.
- **Optional clauses not added** — the optional F10 clause for AC 7 (malformed `holidayId` → `400`) and the optional F8 clause for AC 15 (authenticated caller with none of the three roles → `403`) were not recommended and are not added; they are not part of this story's acceptance criteria.
- **JWT** — local test tokens only; roles come from the `roles` claim; the local test signing key is never committed as a real secret; the real issuer is decided later (still an open gate-1 confirmation).
- **Refined story to Jira** — approved for SCRUM-6 in Jira; on 2027-01-01 the Story Writer applied this text to Jira SCRUM-6 (17 ACs) and set the status to In Progress; the read-back matched.
- **Permissions granted for SCRUM-6** — push and pull requests allowed; merge into `main` only if the automatic build is green and the review has no open problems; update SCRUM-6 in Jira; replace the app in Docker on the approver's own computer and keep its data. Not allowed: force push, changed repository settings, hosting on the internet.
