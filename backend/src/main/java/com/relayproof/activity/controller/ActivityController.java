package com.relayproof.activity.controller;

import com.relayproof.activity.dto.ActivityEventResponse;
import com.relayproof.activity.dto.AuditEventResponse;
import com.relayproof.activity.service.ActivityService;
import com.relayproof.identity.security.CustomUserPrincipal;
import com.relayproof.incident.service.IncidentService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
public class ActivityController {

    private final ActivityService activityService;
    private final IncidentService incidentService;

    public ActivityController(
            ActivityService activityService,
            IncidentService incidentService) {
        this.activityService = activityService;
        this.incidentService = incidentService;
    }

    @GetMapping("/api/v1/incidents/{incidentId}/timeline")
    public List<ActivityEventResponse> incidentTimeline(
            @PathVariable UUID incidentId,
            Authentication authentication) {
        CustomUserPrincipal principal =
                (CustomUserPrincipal) authentication.getPrincipal();
        incidentService.requireVisible(principal, incidentId);
        return activityService.getIncidentTimeline(incidentId);
    }

    @GetMapping("/api/v1/admin/audit-events")
    public Page<AuditEventResponse> auditEvents(
            Authentication authentication,
            @PageableDefault(size = 50, sort = "createdAt", direction = Sort.Direction.DESC)
            Pageable pageable) {
        CustomUserPrincipal principal =
                (CustomUserPrincipal) authentication.getPrincipal();
        return activityService.getAuditEvents(principal.getTeamId(), pageable);
    }
}
