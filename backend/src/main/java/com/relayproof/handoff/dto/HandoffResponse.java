package com.relayproof.handoff.dto;

import com.relayproof.handoff.entity.Handoff;
import com.relayproof.handoff.entity.HandoffStatus;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public record HandoffResponse(
        UUID id,
        UUID incidentId,
        UUID submittedBy,
        String submitterName,
        UUID receiverId,
        String receiverName,
        HandoffStatus status,
        Integer completenessScore,
        Map<String, Object> submissionSnapshot,
        Instant createdAt,
        Instant submittedAt,
        Instant decidedAt,
        List<HandoffEventResponse> events) {

    public static HandoffResponse from(Handoff handoff, List<HandoffEventResponse> events) {
        return new HandoffResponse(
                handoff.getId(),
                handoff.getIncident().getId(),
                handoff.getSubmittedBy().getId(),
                handoff.getSubmittedBy().getFullName(),
                handoff.getReceiver().getId(),
                handoff.getReceiver().getFullName(),
                handoff.getStatus(),
                handoff.getCompletenessScore(),
                handoff.getSubmissionSnapshot(),
                handoff.getCreatedAt(),
                handoff.getSubmittedAt(),
                handoff.getDecidedAt(),
                events
        );
    }
}
