package com.relayproof.investigation.service;

import com.relayproof.activity.service.ActivityService;
import com.relayproof.identity.entity.AppUser;
import com.relayproof.identity.repository.AppUserRepository;
import com.relayproof.identity.security.CustomUserPrincipal;
import com.relayproof.incident.entity.Incident;
import com.relayproof.incident.repository.IncidentRepository;
import com.relayproof.incident.service.IncidentRules;
import com.relayproof.investigation.dto.CreateInvestigationEntryRequest;
import com.relayproof.investigation.dto.InvestigationEntryResponse;
import com.relayproof.investigation.entity.InvestigationEntry;
import com.relayproof.investigation.entity.InvestigationEntryType;
import com.relayproof.investigation.repository.InvestigationEntryRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class InvestigationService {

    private final IncidentRepository incidentRepository;
    private final AppUserRepository appUserRepository;
    private final InvestigationEntryRepository entryRepository;
    private final ActivityService activityService;

    public InvestigationService(
            IncidentRepository incidentRepository,
            AppUserRepository appUserRepository,
            InvestigationEntryRepository entryRepository,
            ActivityService activityService) {
        this.incidentRepository = incidentRepository;
        this.appUserRepository = appUserRepository;
        this.entryRepository = entryRepository;
        this.activityService = activityService;
    }

    @Transactional(readOnly = true)
    public List<InvestigationEntryResponse> list(
            CustomUserPrincipal principal,
            UUID incidentId) {
        requireIncident(principal, incidentId);
        return entryRepository
                .findAllByIncident_IdAndIncident_Team_IdOrderByCreatedAtAscIdAsc(
                        incidentId,
                        principal.getTeamId()
                )
                .stream()
                .map(InvestigationEntryResponse::from)
                .toList();
    }

    @Transactional
    public InvestigationEntryResponse add(
            CustomUserPrincipal principal,
            UUID incidentId,
            CreateInvestigationEntryRequest request) {
        Incident incident = requireIncident(principal, incidentId);
        IncidentRules.requireNotClosed(incident);
        AppUser author = appUserRepository.findById(principal.getId())
                .filter(AppUser::isActive)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED,
                        "Authentication required"
                ));

        if (request.type() == InvestigationEntryType.ATTEMPT
                && (request.outcome() == null || request.outcome().isBlank())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Attempt entries require an outcome"
            );
        }

        InvestigationEntry entry = entryRepository.saveAndFlush(new InvestigationEntry(
                incident,
                author,
                request.type(),
                request.content(),
                request.outcome()
        ));
        Map<String, Object> metadata = Map.of(
                "entryType", entry.getType().name(),
                "entryId", entry.getId().toString()
        );
        activityService.recordIncidentEvent(
                incidentId,
                author.getId(),
                "INVESTIGATION_ENTRY_ADDED",
                metadata
        );
        activityService.recordAuditEvent(
                principal.getTeamId(),
                author.getId(),
                "INVESTIGATION_ENTRY_ADDED",
                "INVESTIGATION_ENTRY",
                entry.getId(),
                Map.of("entryType", entry.getType().name())
        );
        return InvestigationEntryResponse.from(entry);
    }

    private Incident requireIncident(CustomUserPrincipal principal, UUID incidentId) {
        return incidentRepository.findByIdAndTeam_Id(
                        incidentId,
                        principal.getTeamId()
                )
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Incident not found"
                ));
    }
}
