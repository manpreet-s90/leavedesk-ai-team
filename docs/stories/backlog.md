# LeaveDesk MVP — Story Backlog

## Jira mapping (SCRUM, label `leavedesk`)

| Jira key | Type | Title |
|---|---|---|
| SCRUM-4 | Epic | LeaveDesk MVP |
| SCRUM-5 | Story | HR manages leave types |
| SCRUM-6 | Story | HR manages the company holiday calendar |
| SCRUM-7 | Story | HR sets yearly leave quotas for employees |
| SCRUM-8 | Story | Employee views leave balance for a calendar year |
| SCRUM-9 | Story | Employee submits a leave request |
| SCRUM-10 | Story | Employee views own leave requests |
| SCRUM-11 | Story | Manager reviews and decides leave requests |

## Epic: LeaveDesk MVP [SCRUM-4]

**Goal:** Replace Brightwave's spreadsheet-and-email leave process with a simple API that lets employees request leave and see balances, lets managers decide requests, and lets HR configure leave rules. V1 is API-only and keeps the workflow small, correct, and testable.

## Stories

### 1. HR manages leave types [SCRUM-5]

**User story:** As an HR administrator, I want to configure leave types, so that the organization can offer the leave categories employees need.

**Acceptance criteria**
1. Given a bootstrapped system, when an authenticated `EMPLOYEE`, `MANAGER`, or `HR` user calls `GET /api/v1/leave-types`, then the response includes active `CASUAL`, `SICK`, and `EARNED` leave types created by Flyway bootstrap data, each with a unique `code` and a `name`, with no duplicates.
2. Given an authenticated `HR` user, when they submit `POST /api/v1/hr/leave-types` with a unique `code` and a `name`, then a leave type with that `code` and `name` is saved with an immutable `code` and is available in subsequent leave-type lookups.
3. Given an authenticated `HR` user, when they submit `POST /api/v1/hr/leave-types` with a missing required `code` or `name`, or with an invalid request body, then the request is rejected with `400 Bad Request` and RFC 7807 problem details and no leave type is created.
4. Given an existing leave type code, when an authenticated `HR` user submits `POST /api/v1/hr/leave-types` with that same `code`, then the request is rejected with `409 Conflict` and RFC 7807 problem details, and no duplicate leave type is created.
5. Given an existing leave type and an authenticated `HR` user, when they submit `PUT /api/v1/hr/leave-types/{leaveTypeId}` with an updated `name` or `active` status, then the change is saved, is reflected in later `GET /api/v1/leave-types` lookups, and the `code` remains unchanged.
6. Given an existing leave type, when an authenticated `HR` user submits `PUT /api/v1/hr/leave-types/{leaveTypeId}` attempting to change its `code`, then the request is rejected with `400 Bad Request` and RFC 7807 problem details and the existing `code` remains unchanged.
7. Given an existing leave type and an authenticated `HR` user, when they submit `PUT /api/v1/hr/leave-types/{leaveTypeId}` with a missing required field or an invalid request body, then the request is rejected with `400 Bad Request` and RFC 7807 problem details and the existing leave type remains unchanged.
8. Given no leave type exists with the requested `leaveTypeId`, when an authenticated `HR` user submits `PUT /api/v1/hr/leave-types/{leaveTypeId}`, then the request is rejected with `404 Not Found` and RFC 7807 problem details and no leave type is created or modified.
9. Given a configured leave type, when an authenticated `HR` user attempts to delete it, then no delete operation exists and the leave-type record is not deleted; deactivation via `PUT /api/v1/hr/leave-types/{leaveTypeId}` is how HR prevents new use.
10. Given an unauthenticated caller, when they request `GET /api/v1/leave-types`, then access is denied with `401 Unauthorized` and RFC 7807 problem details; when an authenticated `EMPLOYEE`, `MANAGER`, or `HR` user requests `GET /api/v1/leave-types`, then they receive the configured leave types.
11. Given an unauthenticated caller or an authenticated user whose JWT roles do not include `HR` (for example `EMPLOYEE` or `MANAGER`), when they attempt `POST /api/v1/hr/leave-types` or `PUT /api/v1/hr/leave-types/{leaveTypeId}`, then access is denied with `401 Unauthorized` or `403 Forbidden` respectively plus RFC 7807 problem details, and no leave type is created or changed; authorization is enforced from the JWT roles.

**Traceability:** FR-4; SDD §3 (Leave Type module), §4 (LeaveType), §5 (leave-type endpoints), §7 (leave-type rules), §8 (security), §11.

**Out of scope:** Deleting leave types or managing non-leave HR configuration.

---

### 2. HR manages the company holiday calendar [SCRUM-6]

**User story:** As an HR administrator, I want to maintain a single company holiday calendar, so that leave-day calculations exclude company holidays.

**Acceptance criteria**
1. Given an authenticated HR user, when they add a holiday with a date and name, then the holiday is saved in the company holiday list.
2. Given an authenticated HR user, when they update an existing holiday, then the updated holiday details are saved.
3. Given an authenticated HR user, when they remove a holiday, then it no longer appears in the holiday list.
4. Given a holiday date that already exists, when HR attempts to create a holiday or move another holiday to that date, then the request is rejected with a conflict error.
5. Given an authenticated employee, manager, or HR user, when they view holidays, then they receive the company holiday list; when they provide a calendar year filter, then only holidays for that year are returned.
6. Given a holiday list change, when existing leave requests are viewed, then their previously calculated leave-day counts remain unchanged; the change affects only future leave-day calculations.
7. Given an invalid holiday request (for example missing required fields or an invalid year filter), when HR submits it, then the request is rejected with a validation error.
8. Given an unauthenticated user or a non-HR user, when they attempt to create, update, or delete a holiday, then access is denied.

**Traceability:** FR-6, FR-7 (holiday source for working-day exclusion); SDD §3 (Holiday module), §4 (Holiday), §5 (holiday endpoints), §7 (holiday maintenance rules), §8 (security), §11.

**Out of scope:** Multiple regional holiday calendars and automatic holiday imports.

---

### 3. HR sets yearly leave quotas for employees [SCRUM-7]

**User story:** As an HR administrator, I want to set an employee's yearly leave quota by leave type, so that each employee has a defined leave allowance for the calendar year.

**Acceptance criteria**
1. Given an authenticated HR user, an existing employee, and an active leave type, when they set a whole-day quota for a calendar year, then the quota is saved for that employee, leave type, and year.
2. Given a quota already exists for the same employee, leave type, and calendar year, when HR sets the quota again, then the existing quota is updated (not duplicated) and the saved quota is returned.
3. Given an authenticated HR user, when they request an employee's quotas for a calendar year, then the response includes the saved quotas for that employee and year.
4. Given a quota request with a negative value, a non-whole-day value, an invalid four-digit year, or an inactive leave type, when HR submits it, then the request is rejected with a validation error.
5. Given no quota exists for an employee, leave type, and year, when that quota is looked up by balance or quota views, then it is treated as zero quota for that scope.
6. Given an unauthenticated user or a non-HR user, when they attempt to view or set quotas, then access is denied.

**Traceability:** FR-5, FR-8 (quota defines available allowance); SDD §3 (Balance and Quota module), §4 (LeaveQuota, available-balance rule), §5 (quota endpoints), §7 (quota rules), §8 (security), §11, §12 (calendar-year decision).

**Out of scope:** Accrual rules, carry-over, prorated quotas, and employee self-service quota editing.

---

### 4. Employee views leave balance for a calendar year [SCRUM-8]

**User story:** As an employee, I want to view my leave balance for a calendar year, so that I know how much leave I can request.

**Acceptance criteria**
1. Given an authenticated employee, when they request their leave balance for a calendar year, then the response includes one entry per configured leave type showing quota days, approved days, pending reserved days, and available days for that year.
2. Given no quota exists for the employee, leave type, and requested year, when the balance is returned, then that entry shows zero quota and zero available days.
3. Given the employee has pending and approved leave requests in the requested year, when the balance is calculated, then pending days are counted as reserved, approved days are counted as used, and available days equal quota minus approved minus pending reserved.
4. Given a balance request without a year or with an invalid four-digit year, when the employee submits it, then the request is rejected with a validation error.
5. Given an authenticated employee, when they request balances, then only their own balances are returned and no employee identifier is accepted from the caller for this self-service view.
6. Given an unauthenticated user, when they attempt to view balances, then access is denied.

**Traceability:** FR-2, FR-5 (quota input), FR-8 (available balance); SDD §3 (Balance and Quota, Identity mapping), §4 (available-balance rule), §5 (`GET /api/v1/me/leave-balances`), §7 (balance/reservation rules), §8 (security), §11, §12 (pending reserves balance decision).

**Out of scope:** Manager/HR balance visibility beyond the employee's own view (pending client confirmation) and balance exports.

---

### 5. Employee submits a leave request [SCRUM-9]

**User story:** As an employee, I want to submit a whole-day leave request, so that my manager can review it and my leave balance is reserved while it is pending.

**Acceptance criteria**
1. Given an authenticated employee with an assigned manager and sufficient available balance, when they submit a whole-day request for an active leave type and a valid date range, then the request is created as pending and the response includes the date range, leave type, calculated working days, status, and submission time.
2. Given a request that includes weekends or company holidays, when the leave days are calculated, then weekends and company holidays are excluded from the counted leave days.
3. Given a request whose date range has no working days, an end date before the start date, an inactive or unknown leave type, or missing required fields, when the employee submits it, then the request is rejected with a validation error and no leave request is created.
4. Given a pending or approved request for the same employee that overlaps any calendar date in the new request, when the employee submits the new request, then the request is rejected with a conflict/validation error even if the overlap is for a different leave type.
5. Given the employee has insufficient available balance for the requested working days, when they submit the request, then the request is rejected with an error explaining that available leave is insufficient and no balance is reserved.
6. Given a pending request is created, when balances are viewed, then the request's working days are reserved as pending; if the request is later rejected, those reserved days are released.
7. Given a whole-day request that spans calendar years, when it is submitted, then working days are counted per calendar year and the request is allowed only when each affected year's available balance is sufficient.
8. Given an unauthenticated user or a user without an employee role, when they attempt to submit a leave request, then access is denied; the employee identity is taken from the authenticated user, not from caller-supplied employee input.

**Traceability:** FR-1, FR-7, FR-8; SDD §3 (Leave Request, Balance and Quota, Holiday, Identity mapping), §4 (LeaveRequest, available-balance rule, overlap rule, cross-year split), §5 (`POST /api/v1/leave-requests`), §6 (Apply for leave flow), §7 (working-day, overlap, balance, reservation rules), §8 (security), §11, §12 (whole-day, pending reserves, overlap rejected, cross-year split decisions).

**Out of scope:** Partial-day/hourly requests, editing/canceling submitted requests, and attachment/supporting-document uploads.

---

### 6. Employee views own leave requests [SCRUM-10]

**User story:** As an employee, I want to view my submitted leave requests, so that I can track whether each request is pending, approved, or rejected.

**Acceptance criteria**
1. Given an authenticated employee with submitted leave requests, when they request their leave requests, then the response includes only their own requests.
2. Given a returned leave request, when the employee views it, then it shows the date range, leave type, calculated leave days, status, submission time, and decision time when a decision exists.
3. Given a pending leave request, when the employee views it, then it shows pending status and no decision time.
4. Given an approved or rejected leave request, when the employee views it, then it shows the recorded decision status and decision time.
5. Given an unauthenticated user, when they attempt to view employee leave requests, then access is denied.

**Traceability:** FR-1 (employee can see submitted applications), FR-3 (decision outcome visibility); SDD §3 (Leave Request, Identity mapping), §4 (LeaveRequest status/decision fields), §5 (`GET /api/v1/me/leave-requests`), §8 (security), §11.

**Out of scope:** Viewing other employees' requests and filtering/sorting options beyond the default v1 behavior.

---

### 7. Manager reviews and decides leave requests [SCRUM-11]

**User story:** As a manager, I want to review pending leave requests assigned to me and approve or reject them, so that leave decisions are recorded and balances remain correct.

**Acceptance criteria**
1. Given an authenticated manager, when they request pending leave requests, then the response includes only pending requests assigned to that manager, ordered by submission time (oldest first) with a stable tie-breaker.
2. Given a pending request assigned to the authenticated manager and sufficient available balance at decision time, when the manager approves it, then the request becomes approved and records the decision time and deciding manager.
3. Given a pending request assigned to the authenticated manager, when the manager rejects it, then the request becomes rejected, records the decision time and deciding manager, and releases the reserved pending balance.
4. Given a request that is no longer pending, when a manager attempts to decide it again, then the request is rejected with a conflict error and the original decision remains unchanged.
5. Given a request assigned to a different manager, when another manager attempts to view or decide it, then access is denied.
6. Given a pending request whose available balance is no longer sufficient at approval time (including requests that span calendar years), when the manager approves it, then the approval is rejected with an insufficient-balance error and the request remains pending.
7. Given a request that spans calendar years, when the manager approves it, then the approval recheck evaluates each affected calendar year's balance and does not double-count the request's own pending reservation.
8. Given an unauthenticated user or a non-manager user, when they attempt to list or decide manager requests, then access is denied.

**Traceability:** FR-3, FR-8; SDD §3 (Leave Request, Balance and Quota, Identity mapping), §4 (LeaveRequest status transitions, decision metadata, available-balance rule), §5 (`GET /api/v1/manager/leave-requests`, `POST /api/v1/manager/leave-requests/{requestId}/decision`), §6 (Manager approves flow), §7 (authorization, recheck, reservation release, transition rules), §8 (security), §11, §12 (pending reserves/recheck, one manager, cross-year split decisions).

**Out of scope:** Delegation/auto-reassignment of manager decisions, bulk approvals, and manager comments.

## Coverage table

| FR | Story title(s) |
|---|---|
| FR-1 — Employees submit leave applications | Employee submits a leave request; Employee views own leave requests |
| FR-2 — Employees view their leave balance | Employee views leave balance for a calendar year |
| FR-3 — Managers approve or reject applications | Employee views own leave requests; Manager reviews and decides leave requests |
| FR-4 — HR configures leave types; casual, sick, and earned supported | HR manages leave types |
| FR-5 — HR configures yearly quotas | HR sets yearly leave quotas for employees |
| FR-6 — HR maintains the holiday list | HR manages the company holiday calendar |
| FR-7 — Weekends and holidays excluded from leave-day counts | HR manages the company holiday calendar; Employee submits a leave request |
| FR-8 — Prevent booking more leave than available | HR sets yearly leave quotas for employees; Employee views leave balance for a calendar year; Employee submits a leave request; Manager reviews and decides leave requests |

## Open questions

The following items remain open from the human gate 1 approval record and still need client confirmation:

1. What is the source of employee-to-manager assignments and user provisioning, and can an existing source be used? If an employee's manager changes or is unavailable, how should pending requests be reassigned?
2. May managers view relevant employee balances during approval, and may HR view balances for support?
3. What JWT issuer/login integration will be used, including the subject and role claims?
4. Is the "about two months" first-version goal a firm target date?
5. Are there required latency, availability, recovery, audit, or numeric security targets? None are stated in the PDD.

## Story summary

| Story title | FRs | Number of acceptance criteria |
|---|---|---:|
| HR manages leave types | FR-4 | 11 |
| HR manages the company holiday calendar | FR-6, FR-7 | 8 |
| HR sets yearly leave quotas for employees | FR-5, FR-8 | 6 |
| Employee views leave balance for a calendar year | FR-2, FR-5, FR-8 | 6 |
| Employee submits a leave request | FR-1, FR-7, FR-8 | 8 |
| Employee views own leave requests | FR-1, FR-3 | 5 |
| Manager reviews and decides leave requests | FR-3, FR-8 | 8 |
