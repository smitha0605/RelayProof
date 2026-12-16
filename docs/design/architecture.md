# RelayProof — System Architecture

## 1. Architecture decision
Use a **modular monolith**: one Spring Boot backend, one React frontend and one PostgreSQL database. Modules are separated by business responsibility inside a single deployable backend. Do not create microservices.

## 2. Logical architecture

```mermaid
flowchart TB
    U[Engineer / Admin Browser] --> FE[React Web UI]
    FE -->|HTTPS / REST + session cookie| API[Spring Boot API]
    API --> SEC[Spring Security]
    API --> ID[Identity Module]
    API --> INC[Incident Module]
    API --> INV[Investigation Module]
    API --> EVD[Evidence Module]
    API --> HOF[Handoff + Scoring Module]
    API --> ACT[Activity + Audit Module]
    API --> DASH[Dashboard Module]
    ID --> DB[(PostgreSQL)]
    INC --> DB
    INV --> DB
    EVD --> DB
    HOF --> DB
    ACT --> DB
    DASH --> DB
    EVD --> FS[(Private file storage)]
```

## 3. Technology baseline
- Java 21.
- Spring Boot (choose a stable release compatible with Java 21 and pin it).
- Maven Wrapper committed to Git.
- Spring Web, Validation, Spring Data JPA, Spring Security, PostgreSQL driver.
- React + JavaScript + Vite.
- PostgreSQL.
- JUnit 5, Mockito, Spring Boot Test; Testcontainers may be added when Docker is available.
- Vitest + React Testing Library.
- GitHub Actions.
- Docker deferred until deployment preparation.

Do not add Redis, Kafka, microservices, Kubernetes, GraphQL or an AI service to the MVP.

## 4. Backend module boundaries
Each module owns its domain logic and persistence access. Cross-module calls should use public application services, not reach into another module's repositories.

- `identity`: users, roles, login-related configuration, admin user management.
- `incident`: incident lifecycle and incident queries.
- `investigation`: append-only findings, hypotheses, attempts and next steps.
- `evidence`: upload metadata, storage abstraction, authorised download.
- `handoff`: handoff lifecycle, decision history and completeness scoring.
- `activity`: incident timeline events and audit records.
- `dashboard`: read-only summary queries.

Cross-cutting: configuration, exception handling, validation, security and shared response conventions.

## 5. Request flow
Browser → React page → API client → Spring controller → request DTO validation → application service → domain/business rules → repository → PostgreSQL → response DTO → UI.

Controllers must remain thin. Business rules belong in services/domain logic. Never return JPA entities directly from controllers.

## 6. API conventions
- Base path: `/api/v1`.
- JSON for normal APIs; multipart for evidence upload.
- Use DTOs and Bean Validation.
- Return consistent errors (problem-details style is suitable).
- HTTP status: 200/201 success, 204 successful no-content, 400 validation, 401 unauthenticated, 403 forbidden, 404 missing/not visible, 409 state/conflict, 413 too large, 415 unsupported media type.
- Pagination for list endpoints.
- Timestamps in ISO-8601 UTC.
- Use database transactions for multi-record workflow changes.

## 7. Authentication choice
Use Spring Security server-side session authentication for the browser MVP, not JWT. Configure session cookie HttpOnly, SameSite=Lax (or stricter where compatible), Secure in HTTPS deployments; retain CSRF protection. During local HTTP development, Secure cookie behaviour must be configured safely for the development profile. Do not disable CSRF globally just to make React requests work; expose a CSRF token endpoint/cookie strategy and send the token on state-changing requests.

In development, Vite may proxy `/api` to Spring Boot so the browser sees a same-origin API. Production can serve frontend and backend behind one origin/reverse proxy.

## 8. Data ownership and team isolation
Each user belongs to one team in MVP. Every incident belongs to that team. All reads and writes must scope by the authenticated user's team. Do not trust a `teamId` supplied by the browser. Derive team identity from the authenticated principal. Return 404 for inaccessible team-owned records where that avoids disclosing their existence.

## 9. File storage abstraction
Start with local private filesystem storage outside the frontend static directory. Database stores metadata and generated storage key only. Keep a `FileStorageService` interface so storage can later move to object storage without changing business logic.

## 10. Repository layout

```text
relayproof/
├── backend/
│   ├── mvnw
│   ├── pom.xml
│   └── src/
│       ├── main/java/com/relayproof/
│       │   ├── RelayProofApplication.java
│       │   ├── config/
│       │   ├── common/
│       │   ├── identity/
│       │   ├── incident/
│       │   ├── investigation/
│       │   ├── evidence/
│       │   ├── handoff/
│       │   ├── activity/
│       │   └── dashboard/
│       └── test/java/com/relayproof/
├── frontend/
│   ├── package.json
│   └── src/
│       ├── app/
│       ├── api/
│       ├── components/
│       ├── features/
│       │   ├── auth/
│       │   ├── dashboard/
│       │   ├── incidents/
│       │   ├── investigation/
│       │   ├── evidence/
│       │   └── handoffs/
│       └── styles/
├── docs/
├── .github/workflows/
├── .gitignore
├── README.md
└── CLAUDE.md
```

## 11. Architectural quality rules
- Constructor injection only.
- DTOs at API boundaries.
- No business logic in React components or controllers.
- No direct cross-module repository access.
- Database migrations (Flyway recommended) are the schema source of truth; do not rely on Hibernate auto-update outside disposable local experiments.
- Store secrets in environment variables, never Git.
- Use explicit enums and validated state transitions.
- Add tests alongside each feature.
