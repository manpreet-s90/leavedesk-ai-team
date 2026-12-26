# SDD Review — LeaveDesk MVP (LD-1)

**Reviewer role:** Strict senior architecture reviewer  
**Reviewed:** `docs/sdd.md` (Status: Awaiting human approval), `docs/adr/0001-0003`, `docs/pdd.md`, `profiles/java-spring.md`, `AGENTS.md`  
**Scope:** Design review only. No changes made to `docs/sdd.md` or ADRs.

## Summary

The SDD is generally aligned with the PDD and the active stack profile: it keeps a simple modular monolith, covers the required roles/workflows, and correctly treats several PDD assumptions as decisions to confirm. The main risks are a few missing/underspecified MVP behaviors (employee request visibility, zero-day/invalid date handling, and quota-year edge cases), some API/data-model gaps that would create implementation ambiguity, and a small amount of design detail that goes beyond what a 400-employee, two-month, API-only v1 needs.

## Findings

### 1. Over-engineering / complexity beyond a 400-employee, API-only, two-month v1

1. **[Low] Concurrency row-locking is specified as a mechanism before a real contention risk is shown.**  
   - **Where:** `docs/sdd.md` §4 "For consistency under concurrent submissions..." (lines 105-110), §6 flow steps "Begin transaction; lock quota scope".  
   - **Why:** Preventing double-booking is required (FR-8 / PDD assumption), but prescribing quota-row locking is an implementation-level mechanism for a 400-employee internal API with low expected contention. It adds complexity (lock ordering, deadlock awareness, cross-year cases) without evidence it is needed beyond a transactional check.  
   - **Suggested fix:** State the required invariant ("submission/approval must not allow available balance to go negative under concurrent requests for the same employee/type/year") and allow the simplest correct implementation (transactional check with a DB constraint/atomic update or row lock). Keep the mechanism choice in the implementation plan.

2. **[Low] The `Employee and Manager Assignment` module is modeled as a first-class module without any v1-owned capability or source.**  
   - **Where:** `docs/sdd.md` §2-3, §5 ("No employee/manager provisioning endpoint is included...").  
   - **Why:** The PDD does not require employee administration/provisioning. A separate module is not harmful, but for a two-month MVP it risks implied scope.  
   - **Suggested fix:** Reframe as "Identity mapping (minimal)" or an integration boundary owned by Leave Request/Balance only where needed (resolve JWT subject to employee; read manager assignment). Explicitly mark provisioning/assignment source as external prerequisite, not a module to build beyond a read model.

3. **[Low] Approval-flow sequence diagram includes balance internals that are more detailed than needed.**  
   - **Where:** `docs/sdd.md` §6 manager approval diagram (lines 246-250).  
   - **Why:** The diagram shows Balance reading quota/reservations during approval, but the key rule is already stated in §4/§7. The extra detail can drift from implementation (e.g., where reservation exclusion happens).  
   - **Suggested fix:** Simplify the diagram to "Leave Request Service asks Balance Service to recheck availability (excluding current request)"; keep the exact accounting rule in §4/§7 only.

### 2. PDD requirements / business rules missed or wrong

4. **[High] No employee-facing way to see submitted leave requests or their status.**  
   - **Where:** `docs/sdd.md` §5 API table (no `GET /api/v1/me/leave-requests` or equivalent).  
   - **Why:** PDD FR-1 requires employees to submit leave applications; the practical workflow requires seeing what was submitted and whether it is pending/approved/rejected. FR-3 gives managers a pending list, but employees have no equivalent read. This is a functional gap that will make the MVP hard to use and test end-to-end.  
   - **Suggested fix:** Add `GET /api/v1/me/leave-requests` (optionally filterable by status/year) returning the authenticated employee's requests, including status and calculated leave days. Keep it read-only and self-scoped.

5. **[High] Leave-day calculation does not define or reject zero-working-day requests.**  
   - **Where:** `docs/sdd.md` §4/§5/§6/§7; no validation rule for `leaveDays == 0`.  
   - **Why:** FR-7 excludes weekends/holidays. A request that spans only weekends/holidays (or a holiday-only range) would compute to zero days; the current design could create a meaningless pending/approved leave request and reserve/consume nothing, or behave inconsistently. PDD does not ask for this case, but allowing it is a business-rule defect.  
   - **Suggested fix:** Add a validation rule: after excluding weekends and holidays, `leaveDays` must be >= 1; otherwise return an RFC 7807 validation/problem response. Also validate `startDate <= endDate` and that the leave type is active/configured.

6. **[High] Quota-year handling is incomplete for requests spanning a quota-year boundary.**  
   - **Where:** `docs/sdd.md` §4 "If a request spans quota years..." (line 108-110), §8/§11 open decision 2.  
   - **Why:** The PDD assumes yearly quotas (calendar year proposed) and FR-5/FR-8 require quota-based blocking. A single request spanning Dec-Jan cannot be correctly checked against one `LeaveQuota` row. The design stores `quotaYear` on quota but not on request/allocation and gives no rule; this can block implementation or produce incorrect balance enforcement.  
   - **Suggested fix:** Before implementation, decide and document one rule: either (A) reject cross-year requests in v1 with a clear validation error (simplest, suitable for 2-month MVP), or (B) split the request into per-year segments and check/reserve each year's quota transactionally. Reflect the chosen rule in API validation, balance calculation, and data model.

7. **[Medium] "Casual, sick, and earned leave must be supported" is not operationally defined.**  
   - **Where:** `docs/sdd.md` §3/§7 says codes must be supported / "validation/seed configuration"; §5 exposes create/update only.  
   - **Why:** PDD FR-4 requires these three types be supported. The design does not specify whether they are seeded by migration/bootstrap, created by HR, or required as immutable codes. A fresh environment could satisfy the API design but miss the required types.  
   - **Suggested fix:** Specify an explicit bootstrap rule: Flyway seed data (or startup configuration) creates active `CASUAL`, `SICK`, and `EARNED` leave types; HR may manage additional types and/or rename display names if allowed. State whether these codes are mandatory/non-deletable.

8. **[Medium] Balance endpoint semantics are underspecified for "view their leave balance" (FR-2).**  
   - **Where:** `docs/sdd.md` §5 (`GET /api/v1/me/leave-balances`), §5 text "A balance response should identify...".  
   - **Why:** FR-2 requires employees to view leave balance, but the API does not define required query parameters (e.g., `year`), whether it returns all types or one, or behavior when no quota exists. For yearly quotas, "balance" is ambiguous without a quota-year scope.  
   - **Suggested fix:** Define the contract: e.g., `GET /api/v1/me/leave-balances?year=2026` (required or defaulted by an agreed rule) returning one entry per configured leave type for that employee/year with quota/approved/pending/available. Specify the response when quota is missing (404, empty, or zero-balance entry) and pick one consistent behavior.

9. **[Medium] Manager pending-list endpoint is ambiguously specified.**  
   - **Where:** `docs/sdd.md` §5 table shows `GET /api/v1/manager/leave-requests?status=PENDING`; text says "route pending requests..." but does not define filtering behavior.  
   - **Why:** The path includes `status=PENDING` as a literal example, which can be read as the only supported call. FR-3 needs approve/reject capability; listing pending is sufficient, but implementers need to know whether `status` is required, optional, or fixed.  
   - **Suggested fix:** Specify explicitly: `status` is required and must be `PENDING` for v1 (or optional defaulting to `PENDING`), and non-pending values are out of scope / rejected. Also define sorting (e.g., submittedAt ascending).

10. **[Medium] Overlap rule is not fully defined for request boundaries and cancelled/revised requests.**  
    - **Where:** `docs/sdd.md` §4 "Overlapping pending or approved requests..." and §7.  
    - **Why:** PDD proposes rejecting overlapping pending or approved requests for the same employee (assumption). The SDD does not define whether touching boundaries overlap (endDate == next startDate), whether overlaps are checked across leave types (usual answer: yes, an employee cannot be on two leaves same day), or what happens after rejection (resubmission is fine). Missing boundary definition can cause inconsistent enforcement.  
    - **Suggested fix:** Define overlap as any shared calendar date for the same employee where existing request status is `PENDING` or `APPROVED` (across all leave types), inclusive of start/end dates. State that rejected requests do not block.

11. **[Low] PDD measurement proposals are not reflected, but they are explicitly non-requirements.**  
    - **Where:** `docs/pdd.md` §6 assumption about measurement proposals; `docs/sdd.md` §9 omits them.  
    - **Why:** No functional gap; PDD marks these as internal proposals only. Mentioning them as non-goals would avoid accidental scope creep.  
    - **Suggested fix:** Add a brief note in §9 or §1 that no analytics/usage-tracking metrics are in scope for v1 unless confirmed.

### 3. Data model / API design problems

12. **[High] No persistence model for manager decision audit fields beyond nullable columns, and no constraint prevents deciding non-pending requests.**  
    - **Where:** `docs/sdd.md` §4 entity table (`decidedAt`, `decidedByEmployeeId`, status transition described in text only).  
    - **Why:** FR-3 requires approve/reject decisions. Without explicit constraints/state-transition rules, implementations may allow re-deciding approved/rejected requests or storing inconsistent decision metadata.  
    - **Suggested fix:** Specify invariants: `PENDING` => `decidedAt/decidedByEmployeeId` null; `APPROVED/REJECTED` => both set; transitions allowed only `PENDING -> APPROVED|REJECTED`. Enforce in domain service and, where practical, DB checks.

13. **[High] `LeaveQuota.quotaDays` and balance arithmetic use integers with no sign/scale rules.**  
    - **Where:** `docs/sdd.md` §4 (`quotaDays` int, `leaveDays` int).  
    - **Why:** Whole-day v1 is only a PDD assumption (not confirmed). Even for whole days, quotas/leave counts need non-negative constraints and clear units. If half-days are later needed, integer schema becomes a migration problem. Also negative `quotaDays` would break availability.  
    - **Suggested fix:** For v1, explicitly constrain to whole non-negative days (`quotaDays >= 0`, `leaveDays >= 1`) and validate in API/domain. Document that partial-day support would require a schema/type change (e.g., numeric/decimal in day units) and keep that decision visible.

14. **[Medium] Holiday API supports create/update/delete but no list-by-year/range and no uniqueness/update conflict rule beyond date.**  
    - **Where:** `docs/sdd.md` §4 (`date` unique), §5 (`GET /api/v1/holidays`, `POST/PUT/DELETE /api/v1/hr/holidays/{holidayId}`).  
    - **Why:** For 400 employees/company-wide list this is small, but the API contract is ambiguous: does GET return all holidays forever? Can HR update a date to collide with another holiday? Deleting/updating a holiday after requests are submitted changes historical working-day calculations and can retroactively affect balance meaning.  
    - **Suggested fix:** Define `GET /api/v1/holidays?year=YYYY` (or from/to) for practical use; define 409 conflict on duplicate dates. State the rule for historical changes (recommended for MVP: allow changes only with admin awareness; do not recalculate decided requests automatically, or document the effect).

15. **[Medium] Leave Type update semantics are unclear and could break referential/history expectations.**  
    - **Where:** `docs/sdd.md` §4 (`code` unique, `active`), §5 (`PUT /api/v1/hr/leave-types/{leaveTypeId}`), no delete.  
    - **Why:** If `code` is mutable, historical requests/quotas become harder to interpret; if inactive types are excluded from submission but existing quotas remain, behavior is undefined. PDD only requires configuration/support.  
    - **Suggested fix:** Specify: `code` is immutable after creation (or strongly discouraged); `active=false` prevents new requests/quotas? (decide) but preserves history; `name` may be updated. Return 409 on duplicate code.

16. **[Medium] Quota PUT path design is awkward and lacks create-vs-update/idempotency semantics.**  
    - **Where:** `docs/sdd.md` §5 `PUT /api/v1/hr/employees/{employeeId}/leave-quotas/{leaveTypeId}/{year}`.  
    - **Why:** The path encodes three identifiers and assumes the client knows leaveTypeId. It also doesn't state whether PUT creates a missing quota (upsert) or requires existence. This is implementable but easy to get inconsistent.  
    - **Suggested fix:** Define it as an idempotent upsert for the (employee, leaveType, year) scope returning the quota resource; validate year format/range and quotaDays >= 0. Alternatively use `PUT /api/v1/hr/leave-quotas/{quotaId}` after creation, but upsert is simpler for HR config.

17. **[Medium] No API/resource model for employee identity mapping.**  
    - **Where:** `docs/sdd.md` §4 Employee has `authSubject`, `managerId`; §5 has no employee endpoints; §8 says JWT subject is resolved to Employee record.  
    - **Why:** In a real deployment, there is no defined way to create Employee rows or set manager assignments. The SDD says "must be populated from a source agreed..." but gives no minimal contract. This blocks end-to-end use even for an API-only MVP.  
    - **Suggested fix:** Add a minimal integration contract (not necessarily an API): required Employee fields, how `authSubject` is matched to JWT claim, and how manager assignment is loaded (seed/migration, admin SQL/process, or HR endpoint if agreed). If no source exists, explicitly call out a bootstrap script/migration as a v1 prerequisite.

18. **[Low] `LeaveRequest` stores both `leaveDays` and date range but no rule for recalculation on holiday changes.**  
    - **Where:** `docs/sdd.md` §4 (`leaveDays` is calculated whole working-day count at submission).  
    - **Why:** Storing calculated days is good for auditability, but holiday CRUD (§5) can make historical counts appear inconsistent with current holiday data. Not wrong, but needs a stated rule.  
    - **Suggested fix:** State that `leaveDays` is the persisted decision-time calculation; holiday changes do not retroactively recalculate existing requests (and document operational caution).

### 4. Conflicts with the stack profile

19. **[Medium] SDD does not mention the profile's package-layout/testing/error-handling conventions where they affect design deliverables.**  
    - **Where:** `profiles/java-spring.md` §§ "Package layout", "Conventions", "Testing"; `docs/sdd.md` has no implementation-structure section.  
    - **Why:** Not a direct code conflict (SDD is design), but the architect role says "Read the active stack profile before proposing implementation details." The SDD proposes modules/endpoints but omits the required package shape (`com.leavedesk.<module>` with api/service/domain/repository), constructor injection/record DTO/Jakarta Validation/RFC7807 placement, and testing expectations. This can cause downstream plan/implementation drift.  
    - **Suggested fix:** Add a short "Implementation conventions (from stack profile)" section mapping modules to `com.leavedesk.<module>` packages, stating controller DTOs as records, Jakarta Validation, constructor injection, global RFC 7807 handler, and the required test layers (service unit, `@WebMvcTest`, repository Testcontainers).

20. **[Low] Profile mandates PostgreSQL/Flyway/Testcontainers/Docker, but SDD does not mention migration/testing/runtime composition implications.**  
    - **Where:** `profiles/java-spring.md` stack/build/test sections; `docs/sdd.md` §1/§9.  
    - **Why:** Minor omission. The SDD mentions Flyway/PostgreSQL generally but not migration ownership per module or local run composition.  
    - **Suggested fix:** Add a note that schema changes are delivered as Flyway migrations, integration tests use Testcontainers PostgreSQL, and local runtime depends on Docker/PostgreSQL as per profile.

### 5. Mermaid diagrams that would fail to render (or are likely to)

21. **[High] Flowchart node label contains an unquoted slash and `<br/>` in a way that can break Mermaid parsing in some renderers.**  
    - **Where:** `docs/sdd.md` line 43: `Security[Spring Security<br/>JWT role checks]`  
    - **Why:** Mermaid flowchart labels are safest when special characters are quoted. The `/` and `<br/>` combination in an unquoted bracket label can cause parse failures depending on Mermaid version/renderer.  
    - **Suggested fix:** Quote the label:
      ```mermaid
      Security["Spring Security<br/>JWT role checks"]
      ```

22. **[Medium] ER diagram uses nonstandard `datetime` type token and multiple relationships between same entities without disambiguation constraints.**  
    - **Where:** `docs/sdd.md` lines 153-155 (`datetime submittedAt`, `datetime decidedAt`) and lines 113-117 (three relationships between `EMPLOYEE` and `LEAVE_REQUEST`).  
    - **Why:** Mermaid ER syntax accepts many free-form type strings, but `datetime` is inconsistent with the other used types (`date`, `string`) and some validators/renderers are picky. Multiple relationships between the same entities are syntactically valid, but labels can overlap or render ambiguously; more importantly, some Mermaid versions have had parsing/layout issues with repeated entity pairs.  
    - **Suggested fix:** Use a consistent type token such as `timestamp` or `datetime` quoted consistently as `timestamptz`/`timestamp` (pick one supported by your Mermaid renderer) and consider keeping the three EMPLOYEE-LEAVE_REQUEST relationships but verifying render; if it fails, split with aliases in comments or consolidate labels. A safer minimal change is:
      ```text
      datetime submittedAt
      datetime decidedAt
      ```
      to
      ```text
      timestamp submittedAt
      timestamp decidedAt
      ```
      and verify in the project's Mermaid renderer.

23. **[Low] Sequence diagrams use `actor` keyword, which is unsupported by older Mermaid versions.**  
    - **Where:** `docs/sdd.md` lines 200 and 232 (`actor Employee`, `actor Manager`).  
    - **Why:** Modern Mermaid supports `actor`, but older renderers (common in some doc toolchains) only support `participant`. This may fail in stricter/older environments.  
    - **Suggested fix:** If compatibility issues appear, replace with:
      ```text
      participant Employee as Employee
      participant Manager as Manager
      ```
      or `participant Employee` / `participant Manager`.

## Review conclusion

The reviewed draft should not be approved as-is. Findings that could be resolved
without making a human-gated policy decision are addressed below. Cross-year
allocation remains open, and the SDD still requires human approval before
implementation.

## Resolution

1. **Fixed** — specify the non-negative-balance invariant and leave the concurrency mechanism to the implementation plan.
2. **Fixed** — scope this as minimal identity mapping over externally provisioned employee/manager data, not an administration module.
3. **Fixed** — simplify the approval sequence to a balance recheck that excludes the current request.
4. **Fixed** — add a self-scoped employee request list with status and calculated days.
5. **Fixed** — require ordered dates, an active configured type, and at least one working day; invalid requests return RFC 7807 problems.
6. **Disagree** — the cross-year allocation policy remains an explicit human-gate decision in §12; selecting a policy here would bypass that gate.
7. **Fixed** — specify active `CASUAL`, `SICK`, and `EARNED` Flyway bootstrap records.
8. **Fixed** — require a year query and define entries and zero-quota behavior when quota is missing.
9. **Fixed** — make the manager list pending-only and define stable ordering.
10. **Fixed** — define inclusive same-employee date overlap across leave types and exclude rejected requests.
11. **Fixed** — state that proposed analytics/usage metrics are outside v1 unless confirmed.
12. **Fixed** — define decision metadata invariants, legal transitions, and domain/database enforcement.
13. **Fixed** — constrain the proposed whole-day representation to non-negative quotas and at least one leave day; partial days remain an open decision.
14. **Fixed** — define holiday year filtering, duplicate-date conflicts, and non-retroactive request-day calculations.
15. **Fixed** — make leave-type codes immutable and define inactive-type and duplicate-code behavior.
16. **Fixed** — define quota `PUT` as an idempotent upsert with year and non-negative-day validation.
17. **Fixed** — specify JWT `sub` matching and the required external employee/manager-data prerequisite without inventing a provisioning API.
18. **Fixed** — persist decision-time working-day counts and do not recalculate existing requests after holiday changes.
19. **Fixed** — add the active profile's package, DTO, validation, injection, error-handling, and testing conventions.
20. **Fixed** — document Flyway migration ownership and Docker/PostgreSQL/Testcontainers implications.
21. **Fixed** — quote the flowchart labels containing special syntax, remove the sequence-message semicolon, and audit all four diagrams for the reported issue.
22. **Fixed** — use `timestamp` consistently for ER diagram timestamp fields.
23. **Fixed** — use `participant` declarations for broader sequence-diagram renderer compatibility.
