package com.relayproof.incident.dto;

import com.relayproof.incident.entity.IncidentSeverity;
import com.relayproof.incident.entity.IncidentStatus;
import jakarta.validation.constraints.Size;

public record UpdateIncidentRequest(
        @Size(max = 180)
        String title,

        @Size(max = 20_000)
        String description,

        IncidentSeverity severity,

        IncidentStatus status
) {
    public UpdateIncidentRequest {
        if (title != null) {
            title = title.trim();
        }
        if (description != null) {
            description = description.trim();
        }
    }
}
