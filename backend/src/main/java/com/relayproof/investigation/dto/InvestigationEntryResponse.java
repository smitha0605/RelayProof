package com.relayproof.investigation.dto;

import com.relayproof.investigation.entity.InvestigationEntry;
import com.relayproof.investigation.entity.InvestigationEntryType;

import java.time.Instant;
import java.util.UUID;

public record InvestigationEntryResponse(
        UUID id,
        UUID incidentId,
        UUID authorId,
        String authorName,
        InvestigationEntryType type,
        String content,
        String outcome,
        Instant createdAt
) {
    public static InvestigationEntryResponse from(InvestigationEntry entry) {
        return new InvestigationEntryResponse(
                entry.getId(),
                entry.getIncident().getId(),
                entry.getAuthor().getId(),
                entry.getAuthor().getFullName(),
                entry.getType(),
                entry.getContent(),
                entry.getOutcome(),
                entry.getCreatedAt()
        );
    }
}
