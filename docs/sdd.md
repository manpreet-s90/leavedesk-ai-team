# Solution Design Document — LeaveDesk MVP

**Jira:** LD-1 — LeaveDesk MVP discovery
**Status:** Approved at human gate 1 (2026-12-21)
**Source requirements:** [PDD](./pdd.md) and [client brief](./client-brief.md)
**Stack profile:** [Java / Spring](../profiles/java-spring.md)

This design covers the API-only v1. Items identified as proposals or assumptions
are not client-confirmed requirements.

## 1. Context and constraints

- Brightwave currently manages leave for 400 employees using spreadsheets and
  email. V1 should favor a simple workflow that covers the PDD requirements.
- The client would like a first version live in about two months. This is a
  planning target, not a confirmed delivery commitment.
- An API is sufficient for v1; a web UI is not required.
- Team size is unknown. The design therefore favors a small, conventional
  application with minimal operational components.
- The active stack profile specifies Java 21, Spring Boot 3, Spring Data JPA,
  PostgreSQL, Flyway, Spring Security with JWT roles, and Docker.
- The PDD's proposed defaults include whole-day requests, one manager per
  employee, one company-wide holiday list, calendar-year quotas, pending leave
  reservations, and overlap prevention. These were accepted for v1 at human
  gate 1; remaining client confirmations are listed in
  [Open decisions](#12-open-decisions).

## 2. Architecture overview

Use a **modular monolith**: one Spring Boot API and one PostgreSQL database,
organized into leave request, balance and quota, leave-type, holiday, and
minimal identity-mapping modules. This is the simplest style that supports the
bounded MVP workflows, the stated 400-employee context, and a short planning
horizon without introducing distributed-system operations.

Modules communicate through application services in-process. Each module owns
its domain rules and persistence access; cross-module workflows use explicit
service interfaces within the same application. Flyway manages schema changes.
There is no web UI, message broker, cache, or separate service in this design.

```mermaid
flowchart LR
    Clients["API clients"]
    Security["Spring Security<br/>JWT role checks"]
    API["REST API"]
    Requests["Leave Request module"]
    Balance["Balance and Quota module"]
    Types["Leave Type module"]
    Holidays["Holiday module"]
    Identity["Identity mapping (minimal)"]
    DB[("PostgreSQL<br/>Flyway migrations")]

    Clients --> API
    API --> Security
    Security --> Requests
    Security --> Types
    Security --> Holidays
    Requests --> Balance
    Requests --> Holidays
    Requests --> Identity
    Types --> DB
    Holidays --> DB
    Requests --> DB
    Balance --> DB
    Identity --> DB
```

## 3. Modules

| Module | Responsibility | PDD requirements |
|---|---|---|
| Leave Request | Submit requests, route pending requests to the assigned manager, enforce request state transitions, and record approval or rejection. | FR-1, FR-3, FR-7, FR-8 |
| Balance and Quota | Maintain employee/type/year quotas and calculate used, reserved, and available leave. Recheck availability within the approval transaction. | FR-2, FR-5, FR-8 |
| Leave Type | HR configuration of supported leave types, including casual, sick, and earned leave. | FR-4 |
| Holiday | HR maintenance and lookup of company holidays used in working-day calculations. | FR-6, FR-7 |
| Identity mapping (minimal) | Resolve the authenticated employee and read that employee's assigned manager from externally provisioned data. This is an integration boundary/read model, not an employee-administration capability. The provisioning and assignment source is an external prerequisite and remains an open decision. | Supports FR-1, FR-2, FR-3, FR-5 |

## 4. Data model

The following is the proposed logical model. Authentication roles are carried
in the JWT. `authSubject` stores the value matched exactly to the JWT `sub`
claim; `managerId` identifies the employee record of the assigned manager.
Employee and assignment records must be loaded from a source agreed by the
team/client. This is a prerequisite, not a v1 provisioning endpoint or
employee-administration feature.

| Entity | Key fields | Relationships / notes |
|---|---|---|
| Employee | `id`, `authSubject` (unique), `managerId` (nullable) | One employee may be assigned one manager in v1. `managerId` references another Employee. `authSubject` maps the JWT subject to the employee record. |
| LeaveType | `id`, `code` (unique and immutable), `name`, `active` | Active `CASUAL`, `SICK`, and `EARNED` records are created by Flyway bootstrap data to satisfy FR-4. HR may update names and active state; codes cannot be changed and records are not deleted. Inactive types cannot be used for new requests or quota configuration, but remain available for historical records. |
| LeaveQuota | `id`, `employeeId`, `leaveTypeId`, `quotaYear`, `quotaDays` | Belongs to one employee and type. Unique per employee, type, and quota year. HR-managed. Quota year is calendar year. `quotaDays` is a non-negative whole number. A missing quota means zero quota and no available leave for that scope. |
| Holiday | `id`, `date` (unique), `name` | One company-wide list for v1. |
| LeaveRequest | `id`, `employeeId`, `leaveTypeId`, `assignedManagerId`, `startDate`, `endDate`, `leaveDays`, `status`, `submittedAt`, `decidedAt`, `decidedByEmployeeId` | `status` is `PENDING`, `APPROVED`, or `REJECTED`. `leaveDays` is the persisted whole working-day count at submission and must be at least one. The request keeps the manager assigned when submitted so the approver is explicit. |

The available-balance rule is:

`available = quotaDays - approvedLeaveDays - pendingReservedLeaveDays`

Only working days (excluding weekends and configured holidays) contribute to
leave days. A request must have `startDate <= endDate`, use an active
configured leave type, and calculate to at least one working day; otherwise
the API returns an RFC 7807 validation problem and does not create a request.
For a request spanning calendar years, count the working days falling in each
year and charge them against that year's quota; the persisted `leaveDays` is
the total across those years. Pending requests reserve leave at submission;
rejected requests release it. Check availability for each affected quota year
at submission and again before approval. For the approval recheck, exclude the
request being approved from pending reservations in each affected year (its
reservation already accounts for its days); compare its per-year day counts
with the remaining availability. Overlap means sharing any inclusive calendar
date with another request for the same employee, across all leave types, whose
status is `PENDING` or `APPROVED`. Rejected requests do not block.

Submission and approval must preserve the invariant that available balance
never becomes negative for the same employee, leave type, and quota-year
scope. Perform the availability check for every affected quota year and
related request/quota changes transactionally. The implementation may use an
atomic update, a database constraint, row locking, or another correct
strategy; select the simplest correct mechanism in the implementation plan.

Decision metadata must satisfy these invariants: `PENDING` requests have null
`decidedAt` and `decidedByEmployeeId`; `APPROVED` and `REJECTED` requests have
both fields set. The only allowed state transitions are
`PENDING -> APPROVED` and `PENDING -> REJECTED`. Enforce transitions and
assigned-manager authorization in the domain service, and use database checks
where practical to enforce valid statuses and the decision-metadata pairing.
With whole-day requests in v1, enforce `quotaDays >= 0` and
`leaveDays >= 1` in request validation/domain rules and database constraints.
Partial-day support remains an open decision; supporting it would require
changing the day-count representation and related calculations.

```mermaid
erDiagram
    EMPLOYEE ||--o{ LEAVE_REQUEST : submits
    EMPLOYEE ||--o{ LEAVE_QUOTA : receives
    EMPLOYEE ||--o{ EMPLOYEE : manages
    EMPLOYEE ||--o{ LEAVE_REQUEST : assigned_manager
    EMPLOYEE ||--o{ LEAVE_REQUEST : decides
    LEAVE_TYPE ||--o{ LEAVE_QUOTA : limits
    LEAVE_TYPE ||--o{ LEAVE_REQUEST : classifies

    EMPLOYEE {
        uuid id PK
        string authSubject UK
        uuid managerId FK
    }
    LEAVE_TYPE {
        uuid id PK
        string code UK
        string name
        boolean active
    }
    LEAVE_QUOTA {
        uuid id PK
        uuid employeeId FK
        uuid leaveTypeId FK
        int quotaYear
        int quotaDays
    }
    HOLIDAY {
        uuid id PK
        date date UK
        string name
    }
    LEAVE_REQUEST {
        uuid id PK
        uuid employeeId FK
        uuid leaveTypeId FK
        uuid assignedManagerId FK
        date startDate
        date endDate
        int leaveDays
        string status
        timestamp submittedAt
        timestamp decidedAt
        uuid decidedByEmployeeId FK
    }
```

## 5. API design

All endpoints are under `/api/v1`. Requests and responses use JSON; request
validation errors and domain errors use RFC 7807 problem details per the stack
profile. Authenticated calls require a valid JWT. `EMPLOYEE`, `MANAGER`, and
`HR` are JWT roles. A manager may act only on requests assigned to that manager.
Where a role list includes multiple roles, any listed role is permitted.

| Method | Path | Role allowed | FR covered |
|---|---|---|---|
| `POST` | `/api/v1/leave-requests` | EMPLOYEE | FR-1, FR-7, FR-8 |
| `GET` | `/api/v1/me/leave-requests` | EMPLOYEE | FR-1, FR-3 |
| `GET` | `/api/v1/me/leave-balances?year={year}` | EMPLOYEE | FR-2 |
| `GET` | `/api/v1/manager/leave-requests` | MANAGER | FR-3 |
| `POST` | `/api/v1/manager/leave-requests/{requestId}/decision` | MANAGER | FR-3, FR-8 |
| `GET` | `/api/v1/leave-types` | EMPLOYEE, MANAGER, HR | FR-4 |
| `POST` | `/api/v1/hr/leave-types` | HR | FR-4 |
| `PUT` | `/api/v1/hr/leave-types/{leaveTypeId}` | HR | FR-4 |
| `GET` | `/api/v1/hr/employees/{employeeId}/leave-quotas?year={year}` | HR | FR-5 |
| `PUT` | `/api/v1/hr/employees/{employeeId}/leave-quotas/{leaveTypeId}/{year}` | HR | FR-5 |
| `GET` | `/api/v1/holidays?year={year}` | EMPLOYEE, MANAGER, HR | FR-6 |
| `POST` | `/api/v1/hr/holidays` | HR | FR-6 |
| `PUT` | `/api/v1/hr/holidays/{holidayId}` | HR | FR-6 |
| `DELETE` | `/api/v1/hr/holidays/{holidayId}` | HR | FR-6 |

`GET /api/v1/me/leave-requests` returns only the authenticated employee's
requests, including date range, leave type, calculated leave days, status,
submission time, and decision time where present. It is read-only.

`year` is required on the balance endpoint; it scopes the response to the
requested calendar year. Return one entry
per configured leave type for that employee and year, with quota, approved
days, pending reserved days, and available days. A missing quota is represented
as zero quota and zero available days; return `200 OK`, including the zero
entry. The query year must be a four-digit year.

The manager list is fixed to `PENDING` requests assigned to the authenticated
manager; it does not accept a status filter in v1. Sort by `submittedAt`
ascending, then request ID ascending for stable ordering. The decision request
accepts `APPROVE` or `REJECT`, and only a pending request can be decided.

The holiday list accepts an optional `year` filter; without it, return all
configured holidays. The year, when supplied, must be a four-digit year.
Creating or moving a holiday to an already-used date returns `409 Conflict`.
Holiday edits affect calculations for new submissions only: persisted
`leaveDays` on existing requests are not recalculated, and HR must be aware
that changing the list does not rewrite historical request calculations.

Quota `PUT` is an idempotent upsert for the employee, leave type, and year
scope; it returns the quota resource (created or updated). Validate a
four-digit year and non-negative whole `quotaDays`. Duplicate leave-type codes
return `409 Conflict`. Leave-type codes are immutable; `active=false` prevents
new submissions and quota configuration while retaining existing quotas and
request history.

Manager and HR balance visibility during approval/support is a PDD internal
design proposal; the API table limits the minimum balance endpoint to
employees pending a visibility decision.

No employee/manager provisioning endpoint is included because it is not an
explicit PDD capability. Before implementation, the deployment must identify
an external process or source that loads each Employee's unique `authSubject`
matching the JWT `sub`, its `managerId` assignment, and the role claims used
for authorization. Requests and self-service operations depend on those
records being present.

## 6. Key flows

### Apply for leave

```mermaid
sequenceDiagram
    participant Employee
    participant API as Leave Request API
    participant Auth as JWT Security
    participant Service as Leave Request Service
    participant Calendar as Holiday Service
    participant Balance as Balance Service
    participant DB as PostgreSQL

    Employee->>API: Submit type and date range
    API->>Auth: Authenticate and authorize EMPLOYEE
    Auth-->>API: Employee identity
    API->>Service: Create request
    Service->>Calendar: Count working days
    Calendar-->>Service: Days excluding weekends/holidays
    Service->>DB: Begin transaction
    Service->>DB: Check overlap and available balance
    alt Valid request and sufficient balance
        Service->>DB: Save PENDING request and reserved days
        Service->>DB: Commit
        Service-->>API: Created request
        API-->>Employee: 201 Created
    else Invalid range, overlap, or insufficient balance
        Service->>DB: Roll back
        Service-->>API: Domain validation error
        API-->>Employee: RFC 7807 problem
    end
```

### Manager approves

```mermaid
sequenceDiagram
    participant Manager
    participant API as Manager API
    participant Auth as JWT Security
    participant Service as Leave Request Service
    participant Balance as Balance Service
    participant DB as PostgreSQL

    Manager->>API: Decide APPROVE or REJECT
    API->>Auth: Authenticate and authorize MANAGER
    Auth-->>API: Manager identity
    API->>Service: Decide request
    Service->>DB: Begin transaction and load request
    Service->>DB: Verify PENDING and assigned manager
    alt APPROVE
        Service->>Balance: Recheck availability, excluding this request
        Balance-->>Service: Available or insufficient
        alt Sufficient
            Service->>DB: Mark APPROVED and record decision
            Service->>DB: Commit
            Service-->>API: Updated request
            API-->>Manager: 200 OK
        else Insufficient
            Service->>DB: Roll back
            Service-->>API: Insufficient balance problem
            API-->>Manager: RFC 7807 problem
        end
    else REJECT
        Service->>DB: Mark REJECTED and release reservation
        Service->>DB: Commit
        Service-->>API: Updated request
        API-->>Manager: 200 OK
    end
```

## 7. Business rule placement

| Rule | Enforcement point |
|---|---|
| Weekends do not count as leave days. | Leave Request domain service's working-day calculator. |
| Maintained holidays do not count as leave days. | Same calculator, using Holiday module data. |
| Request dates are ordered, the leave type is active/configured, and at least one working day is requested. | Leave Request API validation and domain service; invalid requests return RFC 7807 validation problems without persistence. |
| Requests exceeding available leave are blocked. | Balance service during request submission and again within the manager approval transaction. |
| Concurrent submission/approval cannot make a quota scope's available balance negative. | Availability check and related changes execute transactionally; implementation selects an appropriate atomic update, constraint, lock, or other correct strategy. |
| HR configures yearly quotas. | Quota module and HR-authorized upsert API; enforce uniqueness by employee, leave type, and year, and non-negative whole quota days. |
| HR maintains holidays. | Holiday module and HR-authorized create/update/delete API; reject duplicate dates and do not retroactively recalculate persisted request days. |
| Casual, sick, and earned leave are supported. | Flyway bootstrap data creates active `CASUAL`, `SICK`, and `EARNED` records; HR may update names/active state or configure additional types. Codes are immutable. |
| Pending leave reserves balance; rejection releases it. | Balance calculation derives reservations from request status; rejection changes status, releasing reservation. Accepted at human gate 1. |
| Prevent overlapping pending or approved requests for an employee. | Leave Request domain service, checked transactionally on submission; inclusive shared dates across leave types block, while rejected requests do not. Accepted at human gate 1. |
| A pending request reserves its days, but approval must not count that reservation twice. | Balance service excludes the request being approved from pending reservations during the approval recheck, per affected quota year. Accepted at human gate 1. |
| Record decision metadata consistently and allow only one decision. | Leave Request domain service enforces `PENDING -> APPROVED|REJECTED`; database checks enforce valid status and paired decision fields where practical. |

## 8. Security

- Use Spring Security to validate JWTs and enforce `EMPLOYEE`, `MANAGER`, and
  `HR` role authorization, as required by the active stack profile.
- Derive the employee identity from the authenticated JWT subject and resolve
  it to an Employee record. Do not accept a caller-supplied employee ID for
  employee self-service operations.
- Managers may view/decide only requests whose `assignedManagerId` matches
  their authenticated employee. Decision is allowed only while the request is
  pending.
- HR-only configuration endpoints are restricted to `HR`. Employee balance
  reads are restricted to the authenticated employee.
- The JWT issuer, login flow, key management, and employee provisioning source
  are not specified by the PDD or stack profile; confirm the integration before
  implementation. Transport security and secret handling follow deployment
  policy, which is not specified in the PDD.
- Manager and HR balance visibility is only a proposed internal default and
  should not be enabled without approval of that visibility policy.

## 9. Non-functional requirements

| Requirement | Basis / status |
|---|---|
| Provide the required v1 capabilities through an API; no web UI is required. | Client brief / PDD confirmed delivery scope. |
| Keep v1 simple and sized for the stated 400 employees. | Client brief confirmed context and simplicity intent. This supports a single application and database; it is not a quantified throughput or latency target. |
| Plan against a client-stated goal of about two months, without treating it as a committed date. | Client brief / PDD planning constraint. |
| No analytics or usage-tracking metrics are included in v1. | The PDD lists measurement ideas as internal proposals only; they are not client requirements and remain out of scope unless confirmed. |
| Availability, latency, throughput, recovery, audit retention, and numeric security targets. | Not specified by the PDD. Any targets are proposals and need confirmation; do not infer service-level objectives from the employee count. |

## 10. Implementation conventions

Follow the active [Java / Spring stack profile](../profiles/java-spring.md):
organize each module under `com.leavedesk.<module>` with `api`, `service`,
`domain`, and `repository` packages. Use constructor injection, Java record
DTOs, and Jakarta Bean Validation; handle errors globally as RFC 7807 problem
details. Write service unit tests, controller tests with `@WebMvcTest`, and
repository integration tests with Testcontainers PostgreSQL; maintain at least
80% line coverage for services. Deliver schema changes as Flyway migrations
owned by the relevant module within the application's migration set. Local
runtime and containerized database testing depend on Docker/PostgreSQL as
specified by the stack profile.

## 11. Traceability matrix

| PDD requirement | Modules | Endpoint(s) / enforcement |
|---|---|---|
| FR-1 — Employees submit leave applications. | Leave Request, Identity mapping (minimal) | `POST /api/v1/leave-requests`; `GET /api/v1/me/leave-requests` |
| FR-2 — Employees view their leave balance. | Balance and Quota, Identity mapping (minimal) | `GET /api/v1/me/leave-balances?year={year}` |
| FR-3 — Managers approve or reject applications. | Leave Request, Identity mapping (minimal) | `GET /api/v1/manager/leave-requests`; `POST /api/v1/manager/leave-requests/{requestId}/decision` |
| FR-4 — HR configures leave types; casual, sick, and earned are supported. | Leave Type | `GET /api/v1/leave-types`; `POST /api/v1/hr/leave-types`; `PUT /api/v1/hr/leave-types/{leaveTypeId}` |
| FR-5 — HR configures yearly quotas. | Balance and Quota | `GET /api/v1/hr/employees/{employeeId}/leave-quotas?year={year}`; `PUT /api/v1/hr/employees/{employeeId}/leave-quotas/{leaveTypeId}/{year}` |
| FR-6 — HR maintains the holiday list. | Holiday | `GET /api/v1/holidays?year={year}`; `POST /api/v1/hr/holidays`; `PUT /api/v1/hr/holidays/{holidayId}`; `DELETE /api/v1/hr/holidays/{holidayId}` |
| FR-7 — Weekends and holidays are excluded from leave-day counts. | Leave Request, Holiday | Applied during `POST /api/v1/leave-requests` working-day calculation; Holiday data maintained by HR endpoints. |
| FR-8 — Prevent booking more leave than available. | Leave Request, Balance and Quota | Enforced during `POST /api/v1/leave-requests` and rechecked during manager decision endpoint. |

## 12. Open decisions

The following items were reviewed at human gate 1. Items not decided there
remain for client confirmation before implementing the affected behavior:

1. **Decided —** Pending requests reserve balance on submission, rejection
   releases it, and availability is rechecked before approval.
2. **Decided —** Quotas use calendar years. Requests spanning quota years are
   split by year, with days falling in each quota year charged to that year's
   quota.
3. **Client confirmation pending —** Identify the source of employee-to-manager
   assignments and user provisioning; confirm whether an existing source can
   be used. Decide how pending requests are reassigned if an employee's manager
   changes or is unavailable.
4. **Decided —** Use one company-wide holiday list for v1.
5. **Decided —** Support whole-day requests only in v1.
6. **Decided —** Reject overlapping pending or approved requests for the same
   employee.
7. **Client confirmation pending —** Decide whether managers may view relevant
   employee balances during approval and whether HR may view balances for
   support.
8. **Client confirmation pending —** Confirm the JWT issuer/login integration,
   including subject and role claims.
9. **Client confirmation pending —** Confirm whether “about two months” is a
   firm target date.
10. **Client confirmation pending —** Define any required latency, availability,
    recovery, audit, or numeric security targets; none are stated in the PDD.

---

Prepared for LD-1. Approved for implementation at human gate 1; the client
confirmations listed above remain open.
