package com.relayproof.incident.service;

import com.relayproof.activity.service.ActivityService;
import com.relayproof.identity.entity.AppUser;
import com.relayproof.identity.repository.AppUserRepository;
import com.relayproof.identity.security.CustomUserPrincipal;
import com.relayproof.incident.dto.CreateIncidentRequest;
import com.relayproof.incident.dto.IncidentResponse;
import com.relayproof.incident.dto.UpdateIncidentRequest;
import com.relayproof.incident.entity.Incident;
import com.relayproof.incident.entity.IncidentSeverity;
import com.relayproof.incident.entity.IncidentStatus;
import com.relayproof.incident.repository.IncidentRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;
import java.util.UUID;

@Service
public class IncidentService {

    private final IncidentRepository incidentRepository;
    private final AppUserRepository appUserRepository;
    private final ActivityService activityService;

    public IncidentService(
            IncidentRepository incidentRepository,
            AppUserRepository appUserRepository,
            ActivityService activityService) {
        this.incidentRepository = incidentRepository;
        this.appUserRepository = appUserRepository;
        this.activityService = activityService;
    }

    @Transactional
    public IncidentResponse create(
            CustomUserPrincipal principal,
            CreateIncidentRequest request) {
        AppUser actor = activeActor(principal);
        Incident incident = incidentRepository.saveAndFlush(new Incident(
                actor.getTeam(),
                actor,
                request.title(),
                request.description(),
                request.severity()
        ));
        activityService.recordIncidentEvent(
                incident.getId(),
                actor.getId(),
                "INCIDENT_CREATED",
                Map.of("severity", incident.getSeverity().name())
        );
        activityService.recordAuditEvent(
                actor.getTeam().getId(),
                actor.getId(),
                "INCIDENT_CREATED",
                "INCIDENT",
                incident.getId(),
                Map.of("severity", incident.getSeverity().name())
        );
        return IncidentResponse.from(incident);
    }

    @Transactional(readOnly = true)
    public Page<IncidentResponse> list(
            CustomUserPrincipal principal,
            IncidentStatus status,
            IncidentSeverity severity,
            String query,
            Pageable pageable) {
        return incidentRepository.searchTeamIncidents(
                        principal.getTeamId(),
                        status,
                        severity,
                        normalizeQuery(query),
                        pageable
                )
                .map(IncidentResponse::from);
    }

    @Transactional(readOnly = true)
    public IncidentResponse get(CustomUserPrincipal principal, UUID incidentId) {
        return findVisible(principal, incidentId)
                .map(IncidentResponse::from)
                .orElseThrow(this::notFound);
    }

    @Transactional
    public IncidentResponse update(
            CustomUserPrincipal principal,
            UUID incidentId,
            UpdateIncidentRequest request) {
        Incident incident = findVisible(principal, incidentId)
                .orElseThrow(this::notFound);

        if (request.title() == null
                && request.description() == null
                && request.severity() == null
                && request.status() == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "At least one incident field must be supplied"
            );
        }

        if (request.status() != null
                && !incident.getStatus().canMoveTo(request.status())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "An incident cannot move from " + incident.getStatus()
                            + " to " + request.status()
            );
        }

        if (request.title() != null) {
            if (request.title().isBlank()) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Title must not be blank"
                );
            }
            incident.setTitle(request.title());
        }

        if (request.description() != null) {
            if (request.description().isBlank()) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Description must not be blank"
                );
            }
            incident.setDescription(request.description());
        }

        if (request.severity() != null) {
            incident.setSeverity(request.severity());
        }
        if (request.status() != null) {
            incident.setStatus(request.status());
        }

        Incident saved = incidentRepository.saveAndFlush(incident);
        AppUser actor = activeActor(principal);
        activityService.recordIncidentEvent(
                saved.getId(),
                actor.getId(),
                "INCIDENT_UPDATED",
                Map.of(
                        "severity", saved.getSeverity().name(),
                        "status", saved.getStatus().name()
                )
        );
        activityService.recordAuditEvent(
                actor.getTeam().getId(),
                actor.getId(),
                "INCIDENT_UPDATED",
                "INCIDENT",
                saved.getId(),
                Map.of(
                        "severity", saved.getSeverity().name(),
                        "status", saved.getStatus().name()
                )
        );
        return IncidentResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public void requireVisible(CustomUserPrincipal principal, UUID incidentId) {
        if (findVisible(principal, incidentId).isEmpty()) {
            throw notFound();
        }
    }

    private java.util.Optional<Incident> findVisible(
            CustomUserPrincipal principal,
            UUID incidentId) {
        return incidentRepository.findByIdAndTeam_Id(
                incidentId,
                principal.getTeamId()
        );
    }

    private AppUser activeActor(CustomUserPrincipal principal) {
        return appUserRepository.findById(principal.getId())
                .filter(AppUser::isActive)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED,
                        "Authentication required"
                ));
    }

    private String normalizeQuery(String query) {
        if (query == null || query.isBlank()) {
            return "";
        }
        return query.trim();
    }

    private ResponseStatusException notFound() {
        return new ResponseStatusException(
                HttpStatus.NOT_FOUND,
                "Incident not found"
        );
    }
}
