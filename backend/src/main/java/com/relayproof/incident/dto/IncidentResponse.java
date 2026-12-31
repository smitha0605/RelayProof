package com.relayproof.incident.dto;

import com.relayproof.incident.entity.Incident;
import com.relayproof.incident.entity.IncidentSeverity;
import com.relayproof.incident.entity.IncidentStatus;

import java.time.Instant;
import java.util.UUID;

public record IncidentResponse(
        UUID id,
        String title,
        String description,
        IncidentSeverity severity,
        IncidentStatus status,
        UUID createdBy,
        Instant createdAt,
        Instant updatedAt
) {
    public static IncidentResponse from(Incident incident) {
        return new IncidentResponse(
                incident.getId(),
                incident.getTitle(),
                incident.getDescription(),
                incident.getSeverity(),
                incident.getStatus(),
                incident.getCreatedBy().getId(),
                incident.getCreatedAt(),
                incident.getUpdatedAt()
        );
    }
}
