ALTER TABLE incident ADD COLUMN owner_id UUID REFERENCES app_user(id);

-- Existing incidents: the latest accepted receiver, otherwise the creator.
UPDATE incident i
SET owner_id = COALESCE(
    (SELECT h.receiver_id
     FROM handoff h
     WHERE h.incident_id = i.id AND h.status = 'ACCEPTED'
     ORDER BY h.decided_at DESC
     LIMIT 1),
    i.created_by);

ALTER TABLE incident ALTER COLUMN owner_id SET NOT NULL;
