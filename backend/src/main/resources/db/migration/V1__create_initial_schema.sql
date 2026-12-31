CREATE TABLE team (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name VARCHAR(120) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE app_user (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    team_id UUID NOT NULL REFERENCES team(id),
    full_name VARCHAR(120) NOT NULL,
    email VARCHAR(255) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    role VARCHAR(20) NOT NULL CHECK (role IN ('ADMIN', 'ENGINEER')),
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE incident (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    team_id UUID NOT NULL REFERENCES team(id),
    created_by UUID NOT NULL REFERENCES app_user(id),
    title VARCHAR(180) NOT NULL,
    description TEXT NOT NULL,
    severity VARCHAR(20) NOT NULL CHECK (severity IN ('LOW', 'MEDIUM', 'HIGH', 'CRITICAL')),
    status VARCHAR(20) NOT NULL CHECK (status IN ('OPEN', 'INVESTIGATING', 'RESOLVED', 'CLOSED')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX ix_incident_team_status_updated
    ON incident (team_id, status, updated_at DESC);

CREATE TABLE investigation_entry (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    incident_id UUID NOT NULL REFERENCES incident(id),
    author_id UUID NOT NULL REFERENCES app_user(id),
    entry_type VARCHAR(20) NOT NULL
        CHECK (entry_type IN ('FINDING', 'HYPOTHESIS', 'ATTEMPT', 'NEXT_STEP')),
    content TEXT NOT NULL,
    outcome TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX ix_investigation_entry_incident_created
    ON investigation_entry (incident_id, created_at);

CREATE TABLE evidence (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    incident_id UUID NOT NULL REFERENCES incident(id),
    uploaded_by UUID NOT NULL REFERENCES app_user(id),
    original_filename VARCHAR(255) NOT NULL,
    storage_key VARCHAR(100) NOT NULL UNIQUE,
    detected_content_type VARCHAR(120) NOT NULL,
    size_bytes BIGINT NOT NULL CHECK (size_bytes > 0),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX ix_evidence_incident_created
    ON evidence (incident_id, created_at);

CREATE TABLE handoff (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    incident_id UUID NOT NULL REFERENCES incident(id),
    submitted_by UUID NOT NULL REFERENCES app_user(id),
    receiver_id UUID NOT NULL REFERENCES app_user(id),
    status VARCHAR(20) NOT NULL CHECK (status IN ('DRAFT', 'SUBMITTED', 'RETURNED', 'ACCEPTED')),
    completeness_score INTEGER CHECK (completeness_score BETWEEN 0 AND 100),
    submission_snapshot JSONB,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    submitted_at TIMESTAMPTZ,
    decided_at TIMESTAMPTZ,
    CONSTRAINT ck_handoff_different_users CHECK (submitted_by <> receiver_id)
);

CREATE UNIQUE INDEX uq_handoff_one_submitted_per_incident
    ON handoff (incident_id)
    WHERE status = 'SUBMITTED';

CREATE INDEX ix_handoff_receiver_status_submitted
    ON handoff (receiver_id, status, submitted_at DESC);

CREATE TABLE handoff_event (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    handoff_id UUID NOT NULL REFERENCES handoff(id),
    actor_id UUID NOT NULL REFERENCES app_user(id),
    event_type VARCHAR(20) NOT NULL CHECK (event_type IN ('SUBMITTED', 'RETURNED', 'ACCEPTED')),
    reason TEXT,
    snapshot JSONB,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT ck_handoff_event_return_reason
        CHECK (event_type <> 'RETURNED' OR NULLIF(BTRIM(reason), '') IS NOT NULL)
);

CREATE INDEX ix_handoff_event_handoff_created
    ON handoff_event (handoff_id, created_at);

CREATE TABLE activity_event (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    incident_id UUID NOT NULL REFERENCES incident(id),
    actor_id UUID REFERENCES app_user(id),
    event_type VARCHAR(50) NOT NULL,
    safe_metadata JSONB,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX ix_activity_event_incident_created
    ON activity_event (incident_id, created_at);

CREATE TABLE audit_event (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    team_id UUID NOT NULL REFERENCES team(id),
    actor_id UUID REFERENCES app_user(id),
    action VARCHAR(80) NOT NULL,
    entity_type VARCHAR(40) NOT NULL,
    entity_id UUID,
    safe_metadata JSONB,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX ix_audit_event_team_created
    ON audit_event (team_id, created_at DESC);
