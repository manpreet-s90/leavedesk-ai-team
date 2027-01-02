# SCRUM-5 — Local deployment record

**Date:** 2027-01-01  
**Deployment target:** local computer only (Docker / Colima); nothing is hosted on the internet.  
**Approval:** `docs/approvals/SCRUM-5-release.md` — merge pull request 1 into `main` if the automatic build is green, then start the app with Docker on the owner's computer.  
**Commit:** `5bf67476c217c0fa8e96f9bf9ce56fda97eafc7b` (`main`, merge of pull request #1; GitHub Actions build run on this commit: success)  
**Image:** `leavedesk:5bf6747` — built only from a fresh clone of `main` at the commit above.  
**Stack:** `docker-compose.yml` from that clone: `postgres:17-alpine` (`leavedesk-postgres`) and the app image (`leavedesk-app`, non-root `app` user). Both ports are published on loopback only.  
**Containers:** both left running: `leavedesk-postgres` (healthy) and `leavedesk-app` (running).

A random database password and a random HS256 signing key were generated for this run and stored only in a user-only (`0600`) file in a temporary folder outside the project. Neither value is recorded in this report, the repository, or the application log.

## Checks

| Check | Expected | Actual |
|---|---|---|
| `GET /api/v1/leave-types` without a token | `401` RFC 7807 problem details, `WWW-Authenticate: Bearer` | `401`, `application/problem+json`, `WWW-Authenticate: Bearer` |
| `GET /api/v1/leave-types` with an `EMPLOYEE` signed token | `200` with the three seeded types | `200` — `CASUAL`, `EARNED`, `SICK` |
| `POST /api/v1/hr/leave-types` (`STUDY`) with an `EMPLOYEE` signed token | `403` RFC 7807 | `403`, `application/problem+json` |
| `POST /api/v1/hr/leave-types` (`STUDY`) with an `HR` signed token | `201` with created body | `201` — `code: STUDY`, `active: true`, generated id |
| Same `POST` (`STUDY`) again with the `HR` token | `409` RFC 7807 duplicate code | `409`, `application/problem+json` |
| `GET` a path without a rule, with the `HR` token | `403` | `403`, `application/problem+json` |
| Restart the app container; `GET /api/v1/leave-types` with the `HR` token | `STUDY` is still present | `200` — `CASUAL`, `EARNED`, `SICK`, `STUDY` |
| App log scan: errors; password occurrences; signing-key occurrences; JWT/token occurrences | `0; 0; 0; 0` | `0; 0; 0; 0` |

**Time until the first answer** (from `docker compose --profile app up -d --no-build` to the first HTTP response from the app): **8.27 seconds** (first response was the expected unauthenticated `401`).

## How to stop it

From a checkout of `main` with the same `POSTGRES_PASSWORD` and `JWT_TEST_SIGNING_KEY` environment values (for example the run's user-only env file) and the same image tag:

```sh
docker compose --profile app down
```

Do **not** add `-v` unless the database data should be deleted; without `-v` the `leavedesk-postgres-data` volume and the created `STUDY` row are kept.

## How to go back to an older version

There is no earlier working LeaveDesk application version or image to roll back to:

- Before the merge, `main` was at `5fa06f1`, which contains only project documents, agents and profiles — no application code, Dockerfile, Compose file or tests.
- No previous application image tag exists locally; `leavedesk:5bf6747` is the first application image built for this release. The Compose default `local` tag is mutable and should not be used as a versioned release tag.
- The Flyway migrations (`V1`, `V2`) are forward-only; there are no undo scripts, and no database backup is configured.

To remove this deployment, stop the stack (without `-v` to keep the data) and revert the merge commit on `main` or reset local `main` to `5fa06f1`. That removes the app rather than restoring an older app version. For future releases, start the previous image by tag (for example with `APP_VERSION=<previous short hash>` once such an image exists) and take a database backup first.

## What is missing for production

1. **Identity and secrets:** a real JWT issuer/JWKS with asymmetric signing keys and rotation, issuer/audience validation, revocation/expiry policy, user provisioning and real role claims; a secret manager instead of environment variables (secrets are visible through container inspection and process environment); a least-privilege database runtime user separate from the migration/superuser account.
2. **Network and edge:** HTTPS/TLS termination, reverse proxy/ingress, firewall, no published database port, rate limiting, CORS and security headers; the current setup is local-only and bound to loopback.
3. **Data and recovery:** automated backups, point-in-time recovery, tested restore, encryption at rest, retention policy, a database migration rollback or compensating-migration procedure, and a documented upgrade/rollback runbook.
4. **Build and supply chain:** pin base and database images to patch versions or digests, add image/dependency vulnerability scanning, SBOM and signing, pin Maven, build the image and smoke-test Compose in CI, and verify the image rather than only running Maven.
5. **Runtime hardening:** app health endpoint/healthcheck, restart policies, resource limits, read-only root filesystem, dropped capabilities, `no-new-privileges`, graceful shutdown settings and operational logs.
6. **Operations and release process:** branch protection with required checks/reviews, a staging environment, automated deployment and rollback, metrics/logging/tracing/alerts, audit trail, load/performance/security testing, and documented incident handling.
7. **Process hygiene:** resolve the 7 GitHub review threads and record the human re-review/approval formally in GitHub if required by the team.
