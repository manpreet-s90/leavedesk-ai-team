# PDD Review — LD-1 (LeaveDesk MVP discovery)

**Reviewed:** `docs/pdd.md` (against `docs/client-brief.md` and `agents/product-analyst.md`)  
**Reviewer role:** Strict reviewer (LD-1)  
**Note:** This review does not edit `docs/pdd.md`.

## Findings

1. **[Medium] Success measures add untraceable specifics.**  
   **Where:** PDD “Goals and success measures” (items 1–3).  
   **Issue:** The brief states desired outcomes (less spreadsheet/email mess, apply/see balance, approve/reject) but does not define measures such as “share of leave applications handled through LeaveDesk,” “successful leave applications and balance lookups,” or “number and share…” receiving a decision. The PDD labels them as proposed, which helps, but they can still be read as agreed success criteria.  
   **Suggested fix:** Reframe as example verification checks or explicitly mark each as an internal proposal pending confirmation; keep only outcome statements that are directly traceable to the brief as the core goals.

2. **[Low] Out-of-scope examples are not traceable to the brief.**  
   **Where:** PDD “Out of scope” (notifications, leave cancellation, delegation, integrations).  
   **Issue:** These capabilities are not mentioned in the brief. Naming them is useful, but it introduces product decisions/examples the client did not ask about and may prematurely close future scope discussions.  
   **Suggested fix:** Narrow the statement to “capabilities not requested in the client brief are out of scope for v1” or keep the examples but label them explicitly as non-exhaustive examples, not decisions.

3. **[Low] “Simple system” quality intent is not captured.**  
   **Where:** PDD overall / Goals.  
   **Issue:** The brief asks for “a simple system…” (line 5). The PDD captures functional scope but does not carry the simplicity constraint into goals or MVP framing, which may matter when resolving ambiguous design choices.  
   **Suggested fix:** Add a traceable goal/constraint noting that v1 should favor the simplest workflow that satisfies the brief’s requested capabilities.

4. **[Medium] Leave-type requirement is slightly weakened/ambiguous.**  
   **Where:** PDD FR-4 (“including casual, sick, and earned leave”).  
   **Issue:** The brief says “HR must set leave types (casual, sick, earned)...” which clearly requires those three types to be supported. “Including” can be read as illustrative rather than required.  
   **Suggested fix:** Reword to “HR can configure leave types; casual, sick, and earned leave must be supported” (or equivalent) so the minimum required types are explicit and traceable.

5. **[High] “About two months” is weakened without recording it as a constraint to plan against.**  
   **Where:** PDD “Goals and success measures”, last paragraph.  
   **Issue:** The brief states “We’d like a first version live in about two months…” The PDD correctly notes it is not a confirmed commitment, but it relegates timing to a note and open question. This weakens a clear client expectation and risks scope/planning drift.  
   **Suggested fix:** Keep the non-commitment caveat, but add an explicit planning constraint: “Target first version in about two months (client-stated goal; confirm whether firm).” Ensure scope decisions are evaluated against this target.

6. **[Medium] Missing explicit API-first v1 deliverable framing.**  
   **Where:** PDD “Scope for v1” / assumptions.  
   **Issue:** The brief says “a web UI can come later, an API is fine to start.” The PDD mentions this in scope text and assumptions, but no functional/non-functional scope item states that v1 is delivered as an API. This can weaken an important delivery constraint.  
   **Suggested fix:** Add a scoped v1 deliverable/constraint such as “v1 exposes the required capabilities via an API; no web UI required.” Keep it traceable to the brief.

7. **[High] Brief rule is turned into an open client question (Q8).**  
   **Where:** PDD “Open questions for the client” item 8; Business rules item 3.  
   **Issue:** The brief already states “nobody should be able to book more than they have.” PDD Q8 asks what rules apply when requests exceed available balance (“reject submission, prevent approval, or another behavior”), which reopens a decided constraint. The implementation point (submission vs approval) may need an internal design choice, but the client-facing rule is not ambiguous.  
   **Suggested fix:** Remove Q8 as a client question. Keep the business rule as “requests that would exceed available balance must be blocked.” If needed, record an internal team decision for where enforcement happens (submit-time validation, approval-time validation, or both) with the default being earliest possible enforcement.

8. **[Medium] Overlap/spanning validation question mixes team decision with client confirmation (Q7).**  
   **Where:** PDD “Open questions for the client” item 7.  
   **Issue:** The brief does not mention overlapping requests, but preventing double-booking is a sensible default needed for correctness. Asking the client to decide this invites unnecessary ambiguity. The spanning-weekends/holidays part is partly answered by FR-7/BR-1/BR-2.  
   **Suggested fix:** Split into: (a) team decision/default — reject overlapping pending/approved leave requests for the same employee in v1; (b) internal rule — requests spanning weekends/holidays may be submitted but non-working days are excluded from counted leave days; only ask client if they want an exception.

9. **[Medium] Balance-calculation details are partly team-design decisions, not only client questions (Q1, Q2).**  
   **Where:** PDD “Open questions for the client” items 1–2; Business rule 5; Assumption 2.  
   **Issue:** The client requires balances to be visible and overbooking prevented. How balance is computed/reserved has product-behavior impact, but the team can propose a simple default for MVP instead of blocking on open-ended client questions. Current questions are too broad and risk stalling discovery.  
   **Suggested fix:** Reframe as proposed team defaults for confirmation: available balance = yearly quota minus approved leave (and optionally minus pending leave; pick one). Recommend a simple MVP default (e.g., deduct/reserve on approval or reserve on submission consistently) and ask the client only to confirm the chosen default. Also define “available balance” in business rules.

10. **[Medium] Quota/balance scoping question contains decisions the team should default (Q5).**  
    **Where:** PDD “Open questions for the client” item 5.  
    **Issue:** The brief states HR configures leave types and yearly quotas; it does not specify quota granularity. Asking whether quotas are per employee, role, or organization is a real product decision, but the team should propose the simplest MVP model rather than outsourcing the whole decision.  
    **Suggested fix:** Make a team default proposal: quotas are defined per leave type per employee for a quota year (simplest to enforce “no more than they have”); HR manages configuration. Ask client only to confirm exceptions (e.g., different quotas by role/grade) are out of v1.

11. **[Medium] Manager-assignment and fallback behavior is partly a team decision (Q6).**  
    **Where:** PDD “Open questions for the client” item 6.  
    **Issue:** The brief only requires that managers approve or reject. Manager assignment source and unavailability handling are not specified, but v1 needs a workable rule. This is mostly an internal product/design decision with minimal client input.  
    **Suggested fix:** Propose a team default: each employee has one assigned manager for v1; requests awaiting an unavailable manager remain pending until reassigned by HR/admin process defined by team. Ask client only for the real reporting structure source if one exists.

12. **[Low] Holiday scope/location question should be defaulted for MVP (Q9).**  
    **Where:** PDD “Open questions for the client” item 9.  
    **Issue:** The brief says “the holiday list” (singular) and gives no regional detail. Asking about location-specific/regional holidays expands scope beyond the brief.  
    **Suggested fix:** Treat as a team default for v1: one company holiday list maintained by HR. Only ask the client if they already operate multiple regional holiday calendars that must be supported in the first version.

13. **[Medium] Quota year/reset question should be narrowed; team can propose default (Q3).**  
    **Where:** PDD “Open questions for the client” item 3; Assumption 1.  
    **Issue:** The quota year/reset date is not specified, but the team can avoid an open-ended question by proposing a default aligned to common practice and making it configurable. Leaving it fully open blocks balance logic.  
    **Suggested fix:** Team proposes default quota year (e.g., calendar year Jan 1–Dec 31) with HR-configurable yearly quotas; ask client to confirm the organization’s leave year start. Record as assumption/default pending confirmation.

14. **[Low] Partial-day/hour support question can be defaulted by team for MVP (Q4).**  
    **Where:** PDD “Open questions for the client” item 4.  
    **Issue:** The brief does not mention partial days/hours. For a “simple system” API-first MVP, whole-day requests are the simplest default. This is primarily a scope decision the team can make and state explicitly.  
    **Suggested fix:** Default v1 to whole-day leave requests only; mark partial-day/hour requests as out of scope unless client confirms they are required for launch.

15. **[Medium] Numeric launch targets question is partly misplaced (Q10).**  
    **Where:** PDD “Open questions for the client” item 10.  
    **Issue:** The client did not provide numeric targets; asking them to invent KPIs may not be useful. The timeline portion is a client confirmation, but success-metric thresholds can be an internal team baseline for MVP validation.  
    **Suggested fix:** Split Q10: keep “Is about two months a firm target date?” as a client question; move numeric metric targets to an internal team proposal (baseline measurements after launch / simple adoption checks) rather than a client-required decision.

16. **[Low] Actor/capability for balance visibility is underspecified but easy to make an internal default.**  
    **Where:** PDD FR-2 / Users and roles.  
    **Issue:** The brief says “people... see their balance.” The PDD limits this to employees, which is reasonable, but does not state whether managers/HR can also view balances when reviewing/configuring. This is not asked by the client; the team should default it.  
    **Suggested fix:** State an internal default: employees can view their own balances; managers/HR visibility is an internal design choice for v1 (minimum: HR can view for support/configuration, manager can view relevant employee balance during approval) and should not be treated as a client requirement unless requested.

## Summary of questions to reclassify (team decisions/defaults vs client questions)

- **Team should decide/default (then confirm only if needed):** Q4, Q7, Q8, Q9, and the implementation-shape parts of Q1/Q2/Q5/Q6/Q10.
- **Legitimate client confirmations:** organization leave-year start/reset (Q3), whether manager mapping source exists outside the system (part of Q6), whether multiple regional holiday calendars are required at launch (part of Q9), and whether “about two months” is a firm date (part of Q10).

## Resolution

1. Replaced unagreed metrics in the goals with brief-backed outcomes; optional measurement ideas are explicitly internal proposals in Assumptions.
2. Narrowed out of scope to capabilities not requested in the brief, without listing unrequested examples.
3. Added the brief's simplicity intent as a goal for v1.
4. Made casual, sick, and earned leave explicit required supported types.
5. Kept the about-two-month target as a planning constraint, explicitly not a confirmed commitment.
6. Stated that an API is sufficient for v1 and a web UI is not required.
7. Made blocking requests that exceed available leave a business rule; documented submission checks and approval rechecks as the proposed enforcement default, and removed the client question about whether to block overbooking.
8. Moved overlap and spanning-day handling to proposed team defaults rather than client questions.
9. Proposed that pending leave reserves balance on submission, rejected requests release it, and availability is checked again before approval; narrowed client confirmation to this proposed policy.
10. Proposed per-employee, per-leave-type yearly quotas managed by HR; removed the open-ended granularity question.
11. Proposed one assigned manager per employee and a team-defined reassignment process; narrowed client confirmation to whether an existing assignment source is used.
12. Proposed one company-wide HR-maintained holiday list; limited client confirmation to whether multiple regional calendars are needed at launch.
13. Proposed a calendar-year quota cycle pending confirmation of the organization's leave-year start.
14. Set whole-day requests as the v1 default; partial-day and hourly requests are not included unless needed for launch.
15. Moved quantitative success measures to internal proposals and retained the timeline only as a target-date confirmation.
16. Added an internal v1 default for employee, manager, and HR balance visibility without presenting it as a client requirement.
