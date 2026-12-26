# Product Description Document (PDD)

**Project:** LeaveDesk MVP  
**Traceability:** LD-1 — Epic: LeaveDesk MVP discovery  
**Source:** [Client brief](./client-brief.md), email from Priya, HR Head, Brightwave Software

## Problem

Brightwave currently manages leave using spreadsheets and email. Priya describes the process as “a mess” for 400 employees. Employees need a way to apply for leave and see their balances, while managers need to approve or reject applications and HR needs to maintain leave types, yearly quotas, and holidays. [Client brief, lines 4–6]

## Users and roles

- **Employee** — apply for leave and see their leave balance. [Client brief, line 5]
- **Manager** — approve or reject leave applications. [Client brief, line 5]
- **HR** — configure leave types, yearly quotas, and the holiday list. [Client brief, line 6]

## Goals and success measures

The goals are to reduce the spreadsheet and email burden, let employees apply for leave and see their balances, enable managers to approve or reject applications, and let HR maintain leave types, yearly quotas, and the holiday list. The system must also exclude weekends and holidays from leave-day counts and prevent employees from booking more leave than they have. [Client brief, lines 4–7]

Keep v1 simple while meeting these requested capabilities. [Client brief, line 5]

**Planning constraint:** The client would like a first version live in about two months. Treat this as a client-stated target for planning, not a confirmed delivery commitment, until confirmed. [Client brief, line 8]

## Scope for v1

1. **FR-1:** Employees can submit leave applications. [Client brief, line 5]
2. **FR-2:** Employees can view their leave balance. [Client brief, line 5]
3. **FR-3:** Managers can approve or reject leave applications. [Client brief, line 5]
4. **FR-4:** HR can configure leave types; casual, sick, and earned leave must be supported. [Client brief, line 6]
5. **FR-5:** HR can configure yearly quotas for leave. [Client brief, line 6]
6. **FR-6:** HR can maintain the holiday list. [Client brief, line 6]
7. **FR-7:** Weekends and holidays are excluded when counting leave days. [Client brief, line 7]
8. **FR-8:** The system prevents an employee from booking more leave than they have available. [Client brief, line 7]

**Delivery constraint:** An API is sufficient for v1; a web UI is not required and can come later. [Client brief, line 8]

## Out of scope

- A web UI for the first version; the client says it can come later. [Client brief, line 8]
- Capabilities not requested in the client brief are out of scope for v1. This is limited to the stated v1 scope and is not a permanent product decision.

## Business rules

- Weekends do not count as leave days. [Client brief, line 7]
- Holidays on the maintained holiday list do not count as leave days. [Client brief, lines 6–7]
- Requests that would exceed an employee's available leave must be blocked. [Client brief, line 7]
- HR configures yearly quotas for leave types. [Client brief, line 6]
- See assumptions for the proposed available-balance calculation and enforcement timing.

## Assumptions

These are proposed team defaults, not requirements stated in the client brief:

- Use a calendar year for yearly quotas, with HR-configured quotas applying per employee and leave type for each quota year. Confirm the organization's leave-year start with the client.
- Available balance is the quota minus approved and pending leave. A pending request reserves leave on submission; rejection releases it. Check availability at submission and recheck before approval so requests cannot exceed the available balance.
- Reject overlapping pending or approved requests for the same employee. Requests spanning weekends or holidays may be submitted, and those non-working days are excluded from the leave-day count; no exception behavior is assumed.
- Support whole-day requests in v1. Partial-day and hourly requests are not included unless the client confirms they are needed for launch.
- Each employee has one assigned manager in v1. Requests remain pending if that manager is unavailable until reassigned through a team-defined HR/admin process. Use an existing manager-assignment source if the client has one.
- Use one company-wide holiday list maintained by HR unless multiple regional calendars are required at launch.
- Employees can view their own balances. For v1, propose that HR can view balances for support and managers can view relevant employee balances during approval; this visibility is an internal design default, not a client requirement.
- If quantitative success measures are useful, the team may propose tracking use of LeaveDesk instead of spreadsheets/email, successful employee applications and balance lookups, and manager decision rates. These are internal measurement proposals only; the client provided no metrics or numeric targets.

The brief accepts an API to start but does not mandate a particular interface or implementation beyond that delivery option. [Client brief, line 8]

## Open questions for the client

1. Does the proposed balance rule—pending requests reserve leave on submission, and rejected requests release it—fit the organization's policy?
2. When does the organization's quota year start?
3. Does the organization have an existing source for employee-to-manager assignments?
4. Does the first version need multiple regional holiday calendars, or is one company-wide list sufficient?
5. Is the client-stated goal of a first version live in about two months a firm target?
