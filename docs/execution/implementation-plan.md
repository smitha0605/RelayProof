# RelayProof — Incremental Implementation Plan

Build in vertical slices. At every milestone: run the app, run tests, inspect changes, commit.

## Current workspace status

The identity, incident, investigation, evidence, handoff, dashboard, activity/audit and React UI implementation slices are present. Local Maven verification passed, but all seven PostgreSQL integration tests were skipped because no isolated test database was configured; live database mappings/workflows and end-to-end browser integration remain unverified. The CI workflow now includes frontend checks, but has not been run on GitHub.

## Milestone 0 — Repository and environment
- Create GitHub repository `relayproof`.
- Add this documentation under `docs/`.
- Add `.gitignore`, `README.md`.
- Verify `java -version`, `mvn -version`, `node -v`, `npm -v`, `git --version`.
- Verify PostgreSQL server is running; `psql` alone is not enough.
- Do not install Docker yet.

**Done when:** clean repository exists and developer setup is documented.

## Milestone 1 — Backend foundation
- Generate Spring Boot Maven project with Java 21.
- Add Web, Validation, Data JPA, Security, PostgreSQL and Flyway dependencies.
- Configure profiles and environment-based DB credentials.
- Add health endpoint, global error response and first Flyway migration.
- Add backend tests and Maven Wrapper.

**Done when:** backend starts, connects to PostgreSQL and migration runs.

## Milestone 2 — Identity and session security
- Team and AppUser entities.
- Secure admin bootstrap.
- Login/logout/current-user endpoints.
- CSRF strategy for React.
- Admin create/list/deactivate users.
- Team-scoped security tests.

**Done when:** admin can create an engineer and the engineer can log in; protected APIs reject unauthenticated users.

## Milestone 3 — Incidents
- Incident entity, migration, DTOs, repository, service, controller.
- Create/list/detail/update.
- Status and severity validation.
- Timeline/audit event on creation and updates.

**Done when:** incident CRUD works with team isolation and tests.

## Milestone 4 — Investigation workspace
- Append-only entry model and API.
- FINDING, HYPOTHESIS, ATTEMPT, NEXT_STEP.
- ATTEMPT requires outcome.
- Chronological display and tests.

## Milestone 5 — Evidence
- Private local file storage abstraction.
- Allowlist, MIME detection, size limit, generated key.
- Authenticated upload/list/download.
- Team isolation and upload security tests.

## Milestone 6 — Handoff and scoring
- Handoff and HandoffEvent models.
- Completeness scorer with unit tests.
- Draft, submit, accept, return, resubmit.
- Transactional activity/audit events.
- Partial unique index and concurrency handling.
- Receiver-only authorisation.

## Milestone 7 — React frontend
- Vite React app, router, API client and auth state.
- Login, dashboard, incidents, incident detail.
- Investigation and evidence.
- Handoff preparation/review.
- User administration and audit.
- Component tests.

Frontend work can begin earlier with mock data, but integrate against the real API incrementally.

## Milestone 8 — Integration and release
- Full end-to-end workflow.
- Security and regression tests.
- README and screenshots using synthetic data.
- GitHub Actions build/test pipeline.
- Docker and deployment only after local application is stable.


