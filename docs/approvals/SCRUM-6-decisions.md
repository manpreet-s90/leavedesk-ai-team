# SCRUM-6 plan and refinement decisions human approval

- **Date:** 2027-01-01
- **Approver:** Mannu (human approver)

## Decisions

- **D1 — success status codes, bodies, list ordering:** Accepted as proposed — `POST /api/v1/hr/holidays` → `201 Created` with the created holiday body and no `Location` header; `PUT /api/v1/hr/holidays/{holidayId}` → `200 OK` with the updated body; `DELETE /api/v1/hr/holidays/{holidayId}` → `204 No Content` with no body; `GET /api/v1/holidays` → `200 OK` array of `{id, date, name}`; the holiday list is ordered by `date` ascending.
- **D2 — `PUT` semantics, unknown IDs, remove semantics:** Accepted as proposed — `PUT` is a full replacement of `date` and `name`; re-sending a holiday's own current date is not a duplicate-date conflict; unknown `holidayId` on `PUT`/`DELETE` → `404 Not Found` RFC 7807 with nothing created, changed, or deleted; removal is a hard delete (no deactivation or `active` state).
- **D3 — four-digit year rule:** Accepted as proposed — a supplied `year` must be exactly four ASCII digits, otherwise `400 Bad Request` RFC 7807 for any allowed role (`EMPLOYEE`/`MANAGER`/`HR`); a valid four-digit year with no holidays → `200 OK` `[]`. The same rule and wording is adopted for SCRUM-7 (quota year) and SCRUM-8 (balance year), recorded here as one consistency decision across the three stories.
- **D3 sub-question — `year=0000`:** Accepted as proposed — `0000` is a valid four-digit year, so `GET /api/v1/holidays?year=0000` returns `200 OK` with `[]`. `0000` is **not** added to AC 11's invalid examples and the `0001`–`9999` range alternative is not taken.
- **D3 sub-question — repeated `year` query parameters:** Left unspecified for v1 — no extra rule and no test for repeated `year` parameters.
- **D4 — initial holiday data:** Accepted as proposed — no seeded holidays; the list starts empty and returns `[]` until HR creates holidays.
- **D5 — restrictions on dates HR may maintain:** Accepted as proposed — no restriction beyond date uniqueness; past dates, weekend dates, any four-digit year, and duplicate names on different dates are accepted.
- **D6 — field formats and validation:** Accepted as proposed — `date` required and an ISO-8601 calendar date (`yyyy-MM-dd`); `name` required and non-blank; no length limit and no trimming or case normalisation; applied to create and update.
- **D7 — AC 6 restatement and verification split:** Accepted as proposed — the criterion is restated as the SCRUM-6 invariant (refined AC 14) plus the support note that the end-to-end check is verified in SCRUM-9/SCRUM-10, and this story adds no leave-request feature.
- **D8 — security AC coverage and FR-7 traceability note:** Accepted as proposed — refined ACs 15 and 16 cover read and write denial (`401`/`403` RFC 7807 from JWT roles), and the FR-7 scope note is kept in the traceability section.
- **Wording fix F5a (AC 10):** Accepted — AC 10 gains "ordered by `date` ascending".
- **Wording fix F12 (AC 17):** Accepted — AC 17 becomes: "Given the holiday capability delivered by this story, when the exposed API is inspected, then only the four holiday endpoints in SDD §5 are implemented — `GET /api/v1/holidays?year={year}`, `POST /api/v1/hr/holidays`, `PUT /api/v1/hr/holidays/{holidayId}`, `DELETE /api/v1/hr/holidays/{holidayId}` — no other holiday path or method returns holiday data, and no leave-request behaviour is added."
- **Wording fix F11 (refined AC intro):** Accepted — the error conventions read: "validation errors → `400 Bad Request`, unknown holiday → `404 Not Found` (D2), unauthenticated → `401 Unauthorized`, authenticated but wrong role → `403 Forbidden`, duplicate holiday date → `409 Conflict`".
- **Optional wording clauses not added:** The optional F10 clause for AC 7 (malformed `holidayId` → `400 Bad Request`) and the optional F8 clause for AC 15 (authenticated caller with none of the three roles → `403 Forbidden`) were not recommended by the analysis and are **not** added to the acceptance criteria. The existing project behaviour behind both (type-mismatch `400`, existing `403` access-denied handler) is unchanged and unstated in the ACs; any test for it covers existing behaviour, not a new SCRUM-6 requirement.
- **JWT:** Local test tokens only for SCRUM-6; roles are read from the `roles` claim; a local test signing key is used and is never committed as a real secret. The real issuer is decided later (still an open gate-1 confirmation).
- **Refined story to Jira:** Yes — the refined story in `docs/stories/SCRUM-6-story.md` (17 ACs with the wording fixes above) is approved for SCRUM-6 in Jira and is applied by the Story Writer in the next stage. This approval records the decision; it does not itself change Jira.

## Scope limits from this approval

- **Permitted for SCRUM-6:** push the story branch and open a pull request; merge into `main` only if the automatic build is green and the review has no open problems; update SCRUM-6 in Jira; replace the app in Docker on the approver's own computer while keeping its existing data.
- **Not permitted:** force push, changed repository settings, hosting on the internet.
- **No secrets recorded:** this file records decisions and permissions only — no credentials, tokens, or signing key values.
- **Cross-story wording:** the year-rule consistency decision asks for the same rule and wording in SCRUM-7 and SCRUM-8; SCRUM-6 only records it here and in the refined story, and does not modify SCRUM-7, SCRUM-8, or any other Jira issue.
