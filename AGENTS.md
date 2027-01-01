# LeaveDesk

LeaveDesk is a leave management backend for employees, managers, and HR.
The MVP covers leave applications, manager approvals, leave-type configuration, and holidays.

## How We Work

An Orchestrator drives this pipeline:
Product Analyst → Architect → Story Writer → Story Analyst → Planner → Implementer → Test Writer → Test Runner → Doc Writer → Git Agent → PR Author → PR Reviewer → Review Fixer → Deployer.

## Human Gates

- Stop for human approval after the SDD.
- Stop for human approval after the plan, if the plan has open questions.
- Stop for human approval after PR review.
- Stop for human approval before deployment.

## Where Things Live

- `docs/` — PDD, SDD, and ADRs.
- `agents/` — one file per agent.
- `profiles/` — stack rules.
- `plans/` — per-story plans.
- `src/` — code.

## Active Stack Profile

`profiles/java-spring.md` is the active stack profile. Agents must read it before writing code. Switching stacks means switching this line.

## Ground Rules

- Never invent requirements; ask when unsure.
- Never commit secrets.
- Every change must trace to a Jira story key (for example, SCRUM-5).
- Jira project key: SCRUM.
