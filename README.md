# LeaveDesk

LeaveDesk is a leave management backend for employees, managers, and HR, built with Java 21 and Spring Boot 3.5.16 on PostgreSQL with Flyway migrations. Today it implements two stories:

- **Leave-type management (`SCRUM-5`)** — seeded `CASUAL`, `SICK`, and `EARNED` types, list/create/update endpoints, no delete operation.
- **Company holiday calendar (`SCRUM-6`)** — HR lists, creates, updates, and deletes holidays; all three roles (`EMPLOYEE`, `MANAGER`, `HR`) can read the company calendar, optionally filtered by a four-digit `year` (`yyyy-MM-dd` dates, unique `date`, list ordered by `date` ascending). Holidays are stored in the `holiday` table created by Flyway `V3__create_holiday.sql`; nothing is seeded, so the list starts empty.

Both stories share the same JWT role authorization (roles from the token's `roles` claim) and RFC 7807 problem-details errors (`application/problem+json`) for 400/401/403/404/409/415/406/500.

## What you need

- Java 21 (`pom.xml`: `<java.version>21</java.version>`)
- Maven (no version pinned in the project)
- Docker, to run the PostgreSQL 17 container (`docker-compose.yml`: `postgres:17-alpine`) and Testcontainers in tests

## Start it

Environment variables (names from `docker-compose.yml` and `src/main/resources/application.yml`; defaults shown where the files define them):

- `POSTGRES_PASSWORD` — required by `docker-compose.yml`, no default.
- `POSTGRES_DB` — default `leavedesk`.
- `POSTGRES_USER` — default `leavedesk`.
- `POSTGRES_PORT` — default `5432`; published only on `127.0.0.1`.
- `APP_PORT` — default `8080`; published only on `127.0.0.1` for the `app` profile.
- `APP_VERSION` — Docker image tag for the `app` profile, default `local` (image `leavedesk:${APP_VERSION:-local}`).
- `SPRING_DATASOURCE_URL` — default `jdbc:postgresql://localhost:5432/leavedesk`.
- `SPRING_DATASOURCE_USERNAME` — defaults to `POSTGRES_USER` or `leavedesk`.
- `SPRING_DATASOURCE_PASSWORD` — defaults to `POSTGRES_PASSWORD` or empty.
- `JWT_ISSUER` — optional issuer check for local test tokens; empty by default.
- `JWT_JWK_SET_URI` — declared in configuration for future JWKS use; empty by default and not used yet.
- `JWT_TEST_SIGNING_KEY` — required to start the app; a local HS256 test signing key of at least 32 bytes. The value is used as plain UTF-8 text and is not decoded from Base64.

Set `POSTGRES_PASSWORD` and `JWT_TEST_SIGNING_KEY` in your shell, then from the project root run:

```sh
docker compose up -d
mvn spring-boot:run
```

## Run it in Docker

Set `POSTGRES_PASSWORD` and `JWT_TEST_SIGNING_KEY` (PostgreSQL requires a password; Compose passes an empty signing key when `JWT_TEST_SIGNING_KEY` is unset, and the app itself refuses to start without a key of at least 32 bytes), then build and start the app with the database:

```sh
docker compose --profile app up -d --build
```

The app listens only on `127.0.0.1:8080` (override with `APP_PORT`), the database only on `127.0.0.1:5432` (override with `POSTGRES_PORT`), and the app waits for a healthy PostgreSQL. The image is named `leavedesk:${APP_VERSION:-local}` (override with `APP_VERSION`). Without the `app` profile, `docker compose up -d` starts only the database and needs only `POSTGRES_PASSWORD`. The multi-stage `Dockerfile` runs the app as a non-root user and ships neither source code nor Git history.

An automatic build (`.github/workflows/build.yml`) runs `mvn -B clean verify` on every pull request to `main` and every push to `main`.

## Run the tests

```sh
mvn clean verify
```

`clean` removes previously compiled classes and generated files so a stale build cannot hide a problem. The suite has 115 tests: 30 unit, 52 `@WebMvcTest`, 16 Testcontainers PostgreSQL and 17 real-HTTP integration tests. Of these, 66 are new for the holiday calendar (`SCRUM-6`) and the 49 leave-type tests (`SCRUM-5`) remain unchanged and green. Only Docker is needed; the tests set their own database and signing-key properties. Docker must be running because the tests use Testcontainers to start PostgreSQL; without it `mvn clean verify` cannot pass.

## API

| Method | Path | Who may call it |
|---|---|---|
| `GET` | `/api/v1/leave-types` | Authenticated `EMPLOYEE`, `MANAGER`, or `HR` |
| `POST` | `/api/v1/hr/leave-types` | Authenticated `HR` |
| `PUT` | `/api/v1/hr/leave-types/{leaveTypeId}` | Authenticated `HR` |
| `GET` | `/api/v1/holidays` | Authenticated `EMPLOYEE`, `MANAGER`, or `HR`; optional four-digit `year` query parameter (`200` with a filtered list, or `400` when `year` is not exactly four digits) |
| `POST` | `/api/v1/hr/holidays` | Authenticated `HR` (`201` with the created holiday, no `Location` header; `409` on a duplicate `date`) |
| `PUT` | `/api/v1/hr/holidays/{holidayId}` | Authenticated `HR` (`200` with the updated holiday; `404` for an unknown id; `409` on a duplicate `date`) |
| `DELETE` | `/api/v1/hr/holidays/{holidayId}` | Authenticated `HR` (`204` with no body; `404` for an unknown id) |

## Known limits

From `docs/runs/SCRUM-5-verification.md` (including the 2026-12-27 results after review):

- There is no real login service yet. Authentication uses a local HS256 test signing key only; the real JWT issuer, claims, and key management remain a decided-later item.
- The `mvn spring-boot:run` smoke check and `docker compose up -d` runtime smoke were not re-run in the verification step; runtime smoke was covered by earlier plan steps.
- Duplicate-create concurrency is covered by a service unit test and a database unique constraint, but there is no multi-threaded integration race test.
- `active` defaulting is covered at service and controller level; the repository test does not assert a database default beyond `DEFAULT TRUE` in the schema.
- Overall branch coverage is 76.3% (29/38), below overall line coverage (93.8%), because error and infrastructure branches outside the SCRUM-5 service gate are not fully exercised. The enforced service line coverage gate (>= 80%) passes at 100% (34/34).
- No deletion endpoint is exposed (405) and migrations do not delete seeded rows, but there is no database-level guard against manual out-of-band deletion.

From `docs/runs/SCRUM-6-verification.md` (2027-01-01):

- There is still no real JWT issuer; the holiday tests use local HS256 test tokens signed at test runtime with the roles taken from the `roles` claim, as for `SCRUM-5`.
- The `SCRUM-6` runtime smoke check (`mvn spring-boot:run` and `docker compose up -d` against the plan's smoke table) was not run in the verification step, because the already running Docker app and database must not be touched and occupy port 8080; it remains for the later deployment/human stage.
- The end-to-end half of AC 14 — that existing leave requests keep their persisted leave-day counts after a holiday change — is not verifiable yet, because no leave-request module exists; per decision D7 it is verified in `SCRUM-9`/`SCRUM-10`. `SCRUM-6` verifies the invariant structurally (`HolidayService` depends only on `HolidayRepository`) and observably (holiday writes leave `leave_type` data unchanged).
- `HolidayService` line coverage is 97.83% (45/46 lines, and 17/18 branches); the one missed line is the non-duplicate integrity rethrow in `update`. The enforced JaCoCo gate (>= 80% line coverage for `*Service` classes) passes, and project-wide coverage is 95.4% line (270/283) and 82.8% branch (48/58).
- No holidays are seeded, there are no regional or multi-calendar holidays, no automatic holiday import, and no holiday `active`/deactivation state: `DELETE` is a hard delete. No date restriction (past dates, weekends) and no `name` length limit or normalisation apply; only `date` uniqueness is enforced.
- There is no single-holiday read endpoint (`GET /api/v1/holidays/{holidayId}`) and no `POST /api/v1/holidays`; unlisted holiday paths and methods stay denied (AC 17).
- No pull-request review of the SCRUM-6 changes has been recorded yet.

## How the AI team works

An Orchestrator drives a pipeline of specialist agents (Product Analyst, Architect, Story Writer, Story Analyst, Planner, Implementer, Test Writer, Test Runner, Doc Writer, Git Agent, PR Author, PR Reviewer, Review Fixer, Deployer), with human approval gates after the SDD, after PR review, and before deployment. Every change traces to a Jira story key such as `SCRUM-5`. See [AGENTS.md](AGENTS.md) and [agents/](agents/).
