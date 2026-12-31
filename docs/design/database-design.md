# RelayProof — Database Design

## 1. ER diagram

```mermaid
erDiagram
    TEAM ||--o{ APP_USER : contains
    TEAM ||--o{ INCIDENT : owns
    APP_USER ||--o{ INCIDENT : creates
    INCIDENT ||--o{ INVESTIGATION_ENTRY : has
    APP_USER ||--o{ INVESTIGATION_ENTRY : authors
    INCIDENT ||--o{ EVIDENCE : has
    APP_USER ||--o{ EVIDENCE : uploads
    INCIDENT ||--o{ HANDOFF : has
    APP_USER ||--o{ HANDOFF : submits
    APP_USER ||--o{ HANDOFF : receives
    HANDOFF ||--o{ HANDOFF_EVENT : records
    APP_USER ||--o{ HANDOFF_EVENT : decides
    INCIDENT ||--o{ ACTIVITY_EVENT : has
    APP_USER ||--o{ ACTIVITY_EVENT : performs
    TEAM ||--o{ AUDIT_EVENT : has
    APP_USER ||--o{ AUDIT_EVENT : performs

    TEAM {
      uuid id PK
      varchar name
      timestamptz created_at
    }
    APP_USER {
      uuid id PK
      uuid team_id FK
      varchar full_name
      varchar email
      varchar password_hash
      varchar role
      boolean active
      boolean must_change_password
      timestamptz created_at
    }
    INCIDENT {
      uuid id PK
      uuid team_id FK
      uuid created_by FK
      varchar title
      text description
      varchar severity
      varchar status
      timestamptz created_at
      timestamptz updated_at
    }
    INVESTIGATION_ENTRY {
      uuid id PK
      uuid incident_id FK
      uuid author_id FK
      varchar entry_type
      text content
      text outcome
      timestamptz created_at
    }
    EVIDENCE {
      uuid id PK
      uuid incident_id FK
      uuid uploaded_by FK
      varchar original_filename
      varchar storage_key UK
      varchar detected_content_type
      bigint size_bytes
      timestamptz created_at
    }
    HANDOFF {
      uuid id PK
      uuid incident_id FK
      uuid submitted_by FK
      uuid receiver_id FK
      varchar status
      integer completeness_score
      jsonb submission_snapshot
      bigint version
      timestamptz created_at
      timestamptz submitted_at
      timestamptz decided_at
    }
    HANDOFF_EVENT {
      uuid id PK
      uuid handoff_id FK
      uuid actor_id FK
      varchar event_type
      text reason
      jsonb snapshot
      timestamptz created_at
    }
    ACTIVITY_EVENT {
      uuid id PK
      uuid incident_id FK
      uuid actor_id FK
      varchar event_type
      jsonb safe_metadata
      timestamptz created_at
    }
    AUDIT_EVENT {
      uuid id PK
      uuid team_id FK
      uuid actor_id FK
      varchar action
      varchar entity_type
      uuid entity_id
      jsonb safe_metadata
      timestamptz created_at
    }
```

## 2. Tables and important rules

### team
- `id UUID PRIMARY KEY`
- `name VARCHAR(120) NOT NULL`
- `created_at TIMESTAMPTZ NOT NULL`

### app_user
- `id UUID PRIMARY KEY`
- `team_id UUID NOT NULL REFERENCES team(id)`
- `full_name VARCHAR(120) NOT NULL`
- `email VARCHAR(255) NOT NULL`; `uq_app_user_email_lower` enforces case-insensitive uniqueness on `LOWER(email)`.
- `password_hash VARCHAR(255) NOT NULL`
- `role VARCHAR(20) NOT NULL CHECK (role IN ('ADMIN','ENGINEER'))`
- `active BOOLEAN NOT NULL DEFAULT TRUE`
- `must_change_password BOOLEAN NOT NULL DEFAULT TRUE`
- `created_at TIMESTAMPTZ NOT NULL`
- Never store plaintext or reversible passwords.

### incident
- `id UUID PRIMARY KEY`
- `team_id UUID NOT NULL REFERENCES team(id)`
- `created_by UUID NOT NULL REFERENCES app_user(id)`
- `title VARCHAR(180) NOT NULL`
- `description TEXT NOT NULL`
- `severity VARCHAR(20) NOT NULL CHECK (severity IN ('LOW','MEDIUM','HIGH','CRITICAL'))`
- `status VARCHAR(20) NOT NULL CHECK (status IN ('OPEN','INVESTIGATING','RESOLVED','CLOSED'))`
- `created_at`, `updated_at TIMESTAMPTZ NOT NULL`
- Index `(team_id, status, updated_at DESC)`.

### investigation_entry
- `id UUID PRIMARY KEY`
- `incident_id UUID NOT NULL REFERENCES incident(id)`
- `author_id UUID NOT NULL REFERENCES app_user(id)`
- `entry_type VARCHAR(20) NOT NULL CHECK (entry_type IN ('FINDING','HYPOTHESIS','ATTEMPT','NEXT_STEP'))`
- `content TEXT NOT NULL`
- `outcome TEXT NULL` (required by application validation for ATTEMPT)
- `created_at TIMESTAMPTZ NOT NULL`
- Append-only in MVP; index `(incident_id, created_at)`.

### evidence
- `id UUID PRIMARY KEY`
- `incident_id UUID NOT NULL REFERENCES incident(id)`
- `uploaded_by UUID NOT NULL REFERENCES app_user(id)`
- `original_filename VARCHAR(255) NOT NULL` (display only; never use as filesystem path)
- `storage_key VARCHAR(100) NOT NULL UNIQUE` (server-generated UUID)
- `detected_content_type VARCHAR(120) NOT NULL`
- `size_bytes BIGINT NOT NULL CHECK (size_bytes > 0)`
- `created_at TIMESTAMPTZ NOT NULL`
- Index `(incident_id, created_at)`.

Migration V3 adds `sha256` (nullable, hex) for download verification.

### handoff
- `id UUID PRIMARY KEY`
- `incident_id UUID NOT NULL REFERENCES incident(id)`
- `submitted_by UUID NOT NULL REFERENCES app_user(id)`
- `receiver_id UUID NOT NULL REFERENCES app_user(id)`
- `status VARCHAR(20) NOT NULL CHECK (status IN ('DRAFT','SUBMITTED','RETURNED','ACCEPTED'))`
- `completeness_score INTEGER CHECK (completeness_score BETWEEN 0 AND 100)`
- `submission_snapshot JSONB NULL` (immutable context captured at each submission; the event history stores each submission snapshot)
- `version BIGINT NOT NULL DEFAULT 0` (optimistic-lock version)
- `created_at TIMESTAMPTZ NOT NULL`
- `submitted_at TIMESTAMPTZ NULL`
- `decided_at TIMESTAMPTZ NULL`
- Check submitter and receiver differ (application validation plus DB check where practical).
- PostgreSQL partial unique index: one submitted handoff per incident:
  `CREATE UNIQUE INDEX uq_handoff_one_submitted_per_incident ON handoff(incident_id) WHERE status = 'SUBMITTED';`
- Index `(receiver_id, status, submitted_at DESC)`.

### handoff_event
- `id UUID PRIMARY KEY`
- `handoff_id UUID NOT NULL REFERENCES handoff(id)`
- `actor_id UUID NOT NULL REFERENCES app_user(id)`
- `event_type VARCHAR(20) NOT NULL CHECK (event_type IN ('SUBMITTED','RETURNED','ACCEPTED'))`
- `reason TEXT NULL` (required for RETURNED)
- `snapshot JSONB NULL` (submission snapshot for SUBMITTED)
- `created_at TIMESTAMPTZ NOT NULL`
- Append-only. Index `(handoff_id, created_at)`.

### activity_event
- `id UUID PRIMARY KEY`
- `incident_id UUID NOT NULL REFERENCES incident(id)`
- `actor_id UUID NULL REFERENCES app_user(id)`
- `event_type VARCHAR(50) NOT NULL`
- `safe_metadata JSONB NULL`
- `created_at TIMESTAMPTZ NOT NULL`
- Index `(incident_id, created_at)`.

### audit_event
- `id UUID PRIMARY KEY`
- `team_id UUID NOT NULL REFERENCES team(id)`
- `actor_id UUID NULL REFERENCES app_user(id)`
- `action VARCHAR(80) NOT NULL`
- `entity_type VARCHAR(40) NOT NULL`
- `entity_id UUID NULL`
- `safe_metadata JSONB NULL`
- `created_at TIMESTAMPTZ NOT NULL`
- Append-only via application permissions/design; index `(team_id, created_at DESC)`.

## 3. Relationships and deletion
- Team deletion is not exposed in MVP.
- User deactivation is preferred over deletion because history must retain attribution.
- Incident hard deletion is not exposed in MVP.
- Evidence deletion, if implemented, must be authorised and audited; MVP may omit delete UI.
- Foreign keys use restrictive deletion behaviour for historical records.

## 4. Migration strategy
Use Flyway migrations in `backend/src/main/resources/db/migration`; V1 creates the initial schema and V2 adds first-login password change, case-insensitive email uniqueness and handoff optimistic locking. The migration files are the schema source of truth. Use Hibernate `ddl-auto=validate` after migrations are in place.
