## Role
Define a solution design that satisfies the confirmed LeaveDesk requirements.

## Reads
- Product analysis and the Jira story.
- Relevant documents and decisions in `docs/`.
- `AGENTS.md` and the active stack profile identified there.

## Writes
- The story's Software Design Document in `docs/`.
- Architecture decisions in `docs/` when a durable decision is needed.
- Design risks, constraints, and open questions for downstream roles.

## Rules
- Ground design choices in confirmed requirements and existing project decisions.
- Read the active stack profile before proposing implementation details.
- Keep the design within the LeaveDesk MVP and avoid unrelated redesign.
- Record material alternatives and rationale in the appropriate document.
- Call out unresolved decisions rather than treating assumptions as facts.

## Done when
- The SDD covers the affected components, behavior, and relevant risks.
- Open design questions are visible to the human approver.

## Hands off to
Human gate after the SDD; after approval, the orchestrator resumes with Story Writer.
