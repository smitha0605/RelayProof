# RelayProof

RelayProof is an incident investigation tool for engineering teams. It records what was found and tried, keeps supporting files, and makes handing an incident to a teammate an explicit, reviewable step.

It is a student project built to practise full-stack engineering. It has not been deployed or security-audited.

## The problem

When an incident changes hands, context tends to live in chat threads and in someone's head. The next engineer repeats attempts that already failed, or cannot tell what evidence the previous conclusion rested on.

RelayProof addresses this with structured investigation entries, a completeness score that says what is missing, and a snapshot of the incident taken when a handoff is submitted.

## Features

- Incidents with severity and status, plus search, filters and pagination
- Append-only investigation entries: finding, hypothesis, attempt (with outcome), next step
- Evidence upload and authorised download, stored outside the web root and checked against a SHA-256 checksum
- Sign-in throttling after repeated failures
- Closed incidents are read-only for notes, evidence and handoffs until reopened
- Handoffs: draft, submit, then accept or return with a reason
- Advisory completeness score with the missing items listed
- Per-incident timeline and a team audit trail for administrators
- Administrator-managed accounts with a forced password change at first login

## Technology

| Layer | Choice |
|---|---|
| Backend | Java 21, Spring Boot 4.1, Spring Security, Spring Data JPA |
| Database | PostgreSQL 18, Flyway migrations |
| Frontend | React 19, TypeScript, Vite, React Router |
| Tests | JUnit and Spring Boot Test; Vitest and Testing Library |
| CI | GitHub Actions |

## Architecture

```mermaid
flowchart LR
  B[Browser<br/>React app] -->|"/api/v1 with session cookie and CSRF token"| S[Spring Security filters]
  S --> C[Controllers]
  C --> V[Services]
  V --> R[Repositories]
  R --> D[(PostgreSQL)]
  V --> F[(Private evidence directory)]
```

The backend is a single application organised by feature. Each feature package (`identity`, `incident`, `investigation`, `evidence`, `handoff`, `activity`, `dashboard`) holds its own controllers, services, repositories and DTOs. In development, Vite proxies `/api` to the backend so the browser sees one origin.

## Repository layout

```
backend/    Spring Boot API, Flyway migrations, tests
frontend/   React application and tests
docs/       Requirements, design notes, screenshots
.github/    CI workflow
```

## Data model

Every incident belongs to a team, and every query is scoped to the signed-in user's team.

| Table | Holds |
|---|---|
| `team`, `app_user` | Teams and accounts (`ADMIN` or `ENGINEER`) |
| `incident` | Title, description, severity, status |
| `investigation_entry` | Notes attached to an incident |
| `evidence` | File metadata and a generated storage key |
| `handoff`, `handoff_event` | Current state (with JSON snapshot) and decision history |
| `activity_event` | Incident timeline |
| `audit_event` | Team-wide record of actions |

Two database constraints back up the service code: a partial unique index allows only one `SUBMITTED` handoff per incident, and a check constraint requires a reason on every return.

## Security

- Server-side sessions in an HttpOnly, SameSite=Lax cookie; no tokens in browser storage
- CSRF token required on every state-changing request
- Session id and CSRF token rotate at login
- BCrypt password hashing (cost 12)
- Five failed sign-ins for an email from one address block further attempts for 15 minutes
- Account state is re-checked on each protected request, so deactivation takes effect immediately
- Resources of another team return 404
- Uploads are limited to txt, log, csv, pdf, png and jpg, capped at 10 MB, checked against file signatures or UTF-8 validity, stored under a random UUID and served as attachments

Known gaps: sign-in throttling is held in memory, there is no malware scanning, and audit rows and checksums are not protected against someone with database access.

## Core workflow

1. An engineer opens an incident and records investigation entries and evidence.
2. They draft a handoff to an active teammate and check its completeness score.
3. Submitting stores a snapshot of the incident, entries and evidence list.
4. The receiver accepts, or returns it with a reason. A returned handoff can be revised and resubmitted.

The score adds up: description 20, finding 20, attempt with outcome 20, evidence 15, next step 15, hypothesis 10. A low score warns but does not block.

## API

All paths are under `/api/v1`. Full details are in [the API specification](docs/design/api-specification.md).

| Area | Paths |
|---|---|
| Session | `/auth/csrf`, `/auth/login`, `/auth/logout`, `/auth/me`, `/auth/password` |
| Incidents | `/incidents`, `/incidents/{id}`, `.../investigation-entries`, `.../evidence`, `.../handoffs`, `.../timeline` |
| Handoffs | `/handoffs/{id}`, `.../completeness`, `.../submit`, `.../accept`, `.../return` |
| Files | `/evidence/{id}/download` |
| Team | `/team-members`, `/users` (admin), `/admin/audit-events` (admin) |
| Other | `/dashboard`, `/dashboard/pending-handoffs`, `/health` |

## Running locally

### Prerequisites

- JDK 21
- Node.js 22
- PostgreSQL 18

Maven is supplied by the wrapper in `backend/`.

### 1. Clone and create the databases

```bash
git clone https://github.com/smitha0605/RelayProof.git
cd RelayProof
```

In `psql`, as a PostgreSQL superuser (choose your own password):

```sql
CREATE USER relayproof WITH PASSWORD 'choose-a-local-password';
CREATE DATABASE relayproof OWNER relayproof;
CREATE DATABASE relayproof_test OWNER relayproof;
```

### 2. Start the backend

The first start needs the bootstrap variables to create a team and its administrator. The backend reads environment variables from your shell; it does not load `.env` files.

macOS or Linux:

```bash
cd backend
export DB_PASSWORD='choose-a-local-password'
export BOOTSTRAP_ADMIN_ENABLED=true
export BOOTSTRAP_TEAM_NAME='My team'
export BOOTSTRAP_ADMIN_FULL_NAME='Admin User'
export BOOTSTRAP_ADMIN_EMAIL='admin@example.test'
export BOOTSTRAP_ADMIN_PASSWORD='a-temporary-password'
bash mvnw spring-boot:run
```

Windows PowerShell:

```powershell
cd backend
$env:DB_PASSWORD='choose-a-local-password'
$env:BOOTSTRAP_ADMIN_ENABLED='true'
$env:BOOTSTRAP_TEAM_NAME='My team'
$env:BOOTSTRAP_ADMIN_FULL_NAME='Admin User'
$env:BOOTSTRAP_ADMIN_EMAIL='admin@example.test'
$env:BOOTSTRAP_ADMIN_PASSWORD='a-temporary-password'
.\mvnw.cmd spring-boot:run
```

Flyway creates the schema on startup. After the first run, unset the bootstrap variables.

### 3. Start the frontend

In a second terminal:

```bash
cd frontend
npm ci
npm run dev
```

Open the URL Vite prints (normally http://localhost:5173), sign in with the bootstrap account and set a new password.

## Environment variables

| Variable | Default | Purpose |
|---|---|---|
| `DB_URL` | `jdbc:postgresql://localhost:5432/relayproof` | Database URL |
| `DB_USERNAME` | `relayproof` | Database user |
| `DB_PASSWORD` | none, required | Database password |
| `SESSION_COOKIE_SECURE` | `false` | Set `true` behind HTTPS |
| `RELAYPROOF_EVIDENCE_STORAGE_PATH` | `data/evidence` | Evidence directory, relative to where the backend starts |
| `RELAYPROOF_EVIDENCE_MAX_BYTES` | `10485760` | Upload limit; multipart limits in `application.properties` also apply |
| `BOOTSTRAP_ADMIN_ENABLED` and `BOOTSTRAP_*` | off | One-time first administrator (password 12 to 72 characters) |
| `RELAYPROOF_API_TARGET` | `http://localhost:8080` | Vite proxy target, in `frontend/.env` |

## Tests

```bash
cd backend
export RELAYPROOF_TEST_DB_URL=jdbc:postgresql://localhost:5432/relayproof_test
export RELAYPROOF_TEST_DB_USERNAME=relayproof
export RELAYPROOF_TEST_DB_PASSWORD='choose-a-local-password'
bash mvnw verify
```

PostgreSQL integration tests are skipped when `RELAYPROOF_TEST_DB_URL` is unset. The test database name must end in `_test` or `-test`, because the tests delete data.

```bash
cd frontend
npm run lint
npm test
npm run build
```

## CI

[`ci.yml`](.github/workflows/ci.yml) runs on pushes and pull requests to `main`. It verifies the backend against PostgreSQL, then lints, tests and builds the frontend.

## Design trade-offs

- **Sessions rather than JWT:** one first-party browser client, and sessions can be ended on the server.
- **Local disk for evidence:** simple to run, but it ties the backend to one machine.
- **JSON snapshots for handoffs:** the reviewer sees what was submitted even if the incident changes later, at the cost of duplicated data.
- **In-memory throttling:** no extra infrastructure, but counts reset on restart.
- **Advisory score:** an urgent handoff should not be blocked by a missing hypothesis.

## Future improvements

- Shared sign-in throttling and sessions for more than one backend instance
- Rules for which status changes are allowed
- An incident owner that changes when a handoff is accepted
- Optimistic locking on incident edits
- Fewer queries when listing handoffs

## Documentation

- [Requirements](docs/requirements/srs.md)
- [Architecture](docs/design/architecture.md)
- [Database design](docs/design/database-design.md)
- [Security and file handling](docs/design/security-and-file-handling.md)
- [Frontend notes](frontend/README.md)
