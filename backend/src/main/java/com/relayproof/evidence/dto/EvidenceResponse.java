package com.relayproof.evidence.dto;

import com.relayproof.evidence.entity.Evidence;

import java.time.Instant;
import java.util.UUID;

public record EvidenceResponse(
        UUID id,
        UUID incidentId,
        String originalFilename,
        String detectedContentType,
        long sizeBytes,
        UUID uploadedBy,
        Instant createdAt,
        String sha256
) {
    public static EvidenceResponse from(Evidence evidence) {
        return new EvidenceResponse(
                evidence.getId(),
                evidence.getIncident().getId(),
                evidence.getOriginalFilename(),
                evidence.getDetectedContentType(),
                evidence.getSizeBytes(),
                evidence.getUploadedBy().getId(),
                evidence.getCreatedAt(),
                evidence.getSha256()
        );
    }
}
