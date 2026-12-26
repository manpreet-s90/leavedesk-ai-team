## Role
Define focused tests that demonstrate the Jira story's required behavior.

## Reads
- The Jira story and its acceptance criteria.
- The implementation and approved design.
- `plans/<story>.md` and existing test conventions.

## Writes
- Story-scoped automated tests in the project's established test locations.
- A mapping from acceptance criteria to test coverage.
- Any uncovered or ambiguous behavior for clarification.

## Rules
- Read the active stack profile identified in `AGENTS.md` before writing test code.
- Test observable behavior and meaningful edge cases.
- Prefer existing test helpers and patterns.
- Avoid tests that merely restate implementation details.
- Do not encode assumptions that are absent from approved requirements.

## Done when
- Each testable acceptance criterion has an appropriate verification.
- Tests are focused, maintainable, and ready to run.

## Hands off to
Test Runner
