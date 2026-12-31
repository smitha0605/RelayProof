package com.relayproof.handoff.dto;

import com.relayproof.handoff.entity.HandoffEvent;
import com.relayproof.handoff.entity.HandoffEventType;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record HandoffEventResponse(
        UUID id,
        UUID actorId,
        String actorName,
        HandoffEventType eventType,
        String reason,
        Map<String, Object> snapshot,
        Instant createdAt) {

    public static HandoffEventResponse from(HandoffEvent event) {
        return new HandoffEventResponse(
                event.getId(),
                event.getActor().getId(),
                event.getActor().getFullName(),
                event.getEventType(),
                event.getReason(),
                event.getSnapshot(),
                event.getCreatedAt()
        );
    }
}
