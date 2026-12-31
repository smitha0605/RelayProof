package com.relayproof.activity.dto;

import com.relayproof.activity.entity.ActivityEvent;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record ActivityEventResponse(
        UUID id,
        UUID incidentId,
        UUID actorId,
        String eventType,
        Map<String, Object> safeMetadata,
        Instant createdAt
) {
    public static ActivityEventResponse from(ActivityEvent event) {
        return new ActivityEventResponse(
                event.getId(),
                event.getIncidentId(),
                event.getActorId(),
                event.getEventType(),
                event.getSafeMetadata(),
                event.getCreatedAt()
        );
    }
}
