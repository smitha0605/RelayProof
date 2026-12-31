package com.relayproof.dashboard.dto;

import com.relayproof.handoff.dto.HandoffResponse;
import com.relayproof.incident.dto.IncidentResponse;

import java.util.List;

public record DashboardResponse(
        long openIncidents,
        long investigatingIncidents,
        List<IncidentResponse> recentlyUpdatedIncidents,
        List<HandoffResponse> pendingHandoffs) {
}
