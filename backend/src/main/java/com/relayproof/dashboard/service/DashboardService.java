package com.relayproof.dashboard.service;

import com.relayproof.dashboard.dto.DashboardResponse;
import com.relayproof.handoff.dto.HandoffResponse;
import com.relayproof.handoff.service.HandoffService;
import com.relayproof.identity.security.CustomUserPrincipal;
import com.relayproof.incident.dto.IncidentResponse;
import com.relayproof.incident.entity.IncidentStatus;
import com.relayproof.incident.repository.IncidentRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class DashboardService {

    private final IncidentRepository incidentRepository;
    private final HandoffService handoffService;

    public DashboardService(
            IncidentRepository incidentRepository,
            HandoffService handoffService) {
        this.incidentRepository = incidentRepository;
        this.handoffService = handoffService;
    }

    @Transactional(readOnly = true)
    public DashboardResponse getDashboard(CustomUserPrincipal principal) {
        List<IncidentResponse> recent = incidentRepository
                .searchTeamIncidents(
                        principal.getTeamId(),
                        null,
                        null,
                        "",
                        PageRequest.of(0, 5, Sort.by(Sort.Direction.DESC, "updatedAt"))
                )
                .map(IncidentResponse::from)
                .getContent();
        List<HandoffResponse> pending = handoffService.pendingForReceiver(principal);
        return new DashboardResponse(
                incidentRepository.countByTeam_IdAndStatus(
                        principal.getTeamId(), IncidentStatus.OPEN),
                incidentRepository.countByTeam_IdAndStatus(
                        principal.getTeamId(), IncidentStatus.INVESTIGATING),
                recent,
                pending
        );
    }

    @Transactional(readOnly = true)
    public List<HandoffResponse> getPendingHandoffs(CustomUserPrincipal principal) {
        return handoffService.pendingForReceiver(principal);
    }
}
