# LD-1 SDD human gate 1

- **Date:** 2026-12-21
- **Approver:** Mannu (human approver)

## Decisions

- **Design:** APPROVED for implementation.
- **Proposed defaults:** ACCEPTED as proposed for v1 — pending requests reserve balance (rejection releases it, availability rechecked before approval); calendar-year quotas; whole-day requests only; one company-wide holiday list; overlapping pending or approved requests rejected; one manager per employee.
- **Cross-year requests:** SPLIT BY YEAR — days falling in each quota year are charged to that year's quota.

## Client confirmation still needed

- Identify the source of employee-to-manager assignments and user provisioning; confirm whether an existing source can be used. Decide how pending requests are reassigned if an employee's manager changes or is unavailable.
- Decide whether managers may view relevant employee balances during approval and whether HR may view balances for support.
- Confirm the JWT issuer/login integration, including subject and role claims.
- Confirm whether “about two months” is a firm target date.
- Define any required latency, availability, recovery, audit, or numeric security targets; none are stated in the PDD.
