# LeaveDesk

LeaveDesk is a leave management backend for employees, managers, and HR, built with Java 21 and Spring Boot 3.5.16 on PostgreSQL with Flyway migrations. Today it implements only leave-type management from story `SCRUM-5`: seeded `CASUAL`, `SICK`, and `EARNED` types, list/create/update endpoints, JWT role authorization, and RFC 7807 problem-details errors; there is no delete operation.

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

`clean` removes previously compiled classes and generated files so a stale build cannot hide a problem. The suite has 49 tests: 13 unit, 21 `@WebMvcTest`, 6 Testcontainers PostgreSQL and 9 real-HTTP integration tests. Only Docker is needed; the tests set their own database and signing-key properties. Docker must be running because the tests use Testcontainers to start PostgreSQL; without it `mvn clean verify` cannot pass.

## API

| Method | Path | Who may call it |
|---|---|---|
| `GET` | `/api/v1/leave-types` | Authenticated `EMPLOYEE`, `MANAGER`, or `HR` |
| `POST` | `/api/v1/hr/leave-types` | Authenticated `HR` |
| `PUT` | `/api/v1/hr/leave-types/{leaveTypeId}` | Authenticated `HR` |

## Known limits

From `docs/runs/SCRUM-5-verification.md` (including the 2026-12-27 results after review):

- There is no real login service yet. Authentication uses a local HS256 test signing key only; the real JWT issuer, claims, and key management remain a decided-later item.
- The `mvn spring-boot:run` smoke check and `docker compose up -d` runtime smoke were not re-run in the verification step; runtime smoke was covered by earlier plan steps.
- Duplicate-create concurrency is covered by a service unit test and a database unique constraint, but there is no multi-threaded integration race test.
- `active` defaulting is covered at service and controller level; the repository test does not assert a database default beyond `DEFAULT TRUE` in the schema.
- Overall branch coverage is 76.3% (29/38), below overall line coverage (93.8%), because error and infrastructure branches outside the SCRUM-5 service gate are not fully exercised. The enforced service line coverage gate (>= 80%) passes at 100% (34/34).
- No deletion endpoint is exposed (405) and migrations do not delete seeded rows, but there is no database-level guard against manual out-of-band deletion.

## How the AI team works

An Orchestrator drives a pipeline of specialist agents (Product Analyst, Architect, Story Writer, Story Analyst, Planner, Implementer, Test Writer, Test Runner, Doc Writer, Git Agent, PR Author, PR Reviewer, Review Fixer, Deployer), with human approval gates after the SDD, after PR review, and before deployment. Every change traces to a Jira story key such as `SCRUM-5`. See [AGENTS.md](AGENTS.md) and [agents/](agents/).
