package com.relayproof.incident.dto;

import com.relayproof.incident.entity.IncidentSeverity;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateIncidentRequest(
        @NotBlank
        @Size(max = 180)
        String title,

        @NotBlank
        @Size(max = 20_000)
        String description,

        @NotNull
        IncidentSeverity severity
) {
    public CreateIncidentRequest {
        if (title != null) {
            title = title.trim();
        }
        if (description != null) {
            description = description.trim();
        }
    }
}
