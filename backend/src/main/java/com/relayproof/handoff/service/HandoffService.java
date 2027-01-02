package com.relayproof.handoff.service;

import com.relayproof.activity.service.ActivityService;
import com.relayproof.evidence.entity.Evidence;
import com.relayproof.evidence.repository.EvidenceRepository;
import com.relayproof.handoff.dto.CompletenessScoreResponse;
import com.relayproof.handoff.dto.HandoffEventResponse;
import com.relayproof.handoff.dto.HandoffResponse;
import com.relayproof.handoff.entity.Handoff;
import com.relayproof.handoff.entity.HandoffEvent;
import com.relayproof.handoff.entity.HandoffEventType;
import com.relayproof.handoff.entity.HandoffStatus;
import com.relayproof.handoff.repository.HandoffEventRepository;
import com.relayproof.handoff.repository.HandoffRepository;
import com.relayproof.identity.entity.AppUser;
import com.relayproof.identity.repository.AppUserRepository;
import com.relayproof.identity.security.CustomUserPrincipal;
import com.relayproof.incident.entity.Incident;
import com.relayproof.incident.repository.IncidentRepository;
import com.relayproof.incident.service.IncidentRules;
import com.relayproof.investigation.entity.InvestigationEntry;
import com.relayproof.investigation.repository.InvestigationEntryRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class HandoffService {

    private final HandoffRepository handoffRepository;
    private final HandoffEventRepository handoffEventRepository;
    private final IncidentRepository incidentRepository;
    private final AppUserRepository appUserRepository;
    private final InvestigationEntryRepository investigationEntryRepository;
    private final EvidenceRepository evidenceRepository;
    private final CompletenessScorer completenessScorer;
    private final ActivityService activityService;

    public HandoffService(
            HandoffRepository handoffRepository,
            HandoffEventRepository handoffEventRepository,
            IncidentRepository incidentRepository,
            AppUserRepository appUserRepository,
            InvestigationEntryRepository investigationEntryRepository,
            EvidenceRepository evidenceRepository,
            CompletenessScorer completenessScorer,
            ActivityService activityService) {
        this.handoffRepository = handoffRepository;
        this.handoffEventRepository = handoffEventRepository;
        this.incidentRepository = incidentRepository;
        this.appUserRepository = appUserRepository;
        this.investigationEntryRepository = investigationEntryRepository;
        this.evidenceRepository = evidenceRepository;
        this.completenessScorer = completenessScorer;
        this.activityService = activityService;
    }

    @Transactional
    public HandoffResponse create(
            CustomUserPrincipal principal,
            UUID incidentId,
            UUID receiverId) {
        Incident incident = incidentRepository.findByIdAndTeam_Id(
                        incidentId,
                        principal.getTeamId())
                .orElseThrow(this::incidentNotFound);
        IncidentRules.requireNotClosed(incident);
        AppUser submitter = activeActor(principal);
        AppUser receiver = activeReceiver(principal, receiverId);
        Handoff saved = handoffRepository.saveAndFlush(
                new Handoff(incident, submitter, receiver));
        recordActivity(
                saved,
                submitter,
                "HANDOFF_DRAFT_CREATED",
                Map.of("handoffId", saved.getId().toString())
        );
        return response(saved);
    }

    @Transactional(readOnly = true)
    public List<HandoffResponse> listForIncident(
            CustomUserPrincipal principal,
            UUID incidentId) {
        requireIncident(principal, incidentId);
        return handoffRepository
                .findAllByIncident_IdAndIncident_Team_IdOrderByCreatedAtDesc(
                        incidentId,
                        principal.getTeamId())
                .stream()
                .map(this::response)
                .toList();
    }

    @Transactional(readOnly = true)
    public HandoffResponse get(CustomUserPrincipal principal, UUID handoffId) {
        return response(findVisible(principal, handoffId));
    }

    @Transactional(readOnly = true)
    public CompletenessScoreResponse getCompleteness(
            CustomUserPrincipal principal,
            UUID handoffId) {
        Handoff handoff = findVisible(principal, handoffId);
        return score(handoff.getIncident(), principal.getTeamId());
    }

    @Transactional
    public HandoffResponse updateReceiver(
            CustomUserPrincipal principal,
            UUID handoffId,
            UUID receiverId) {
        if (receiverId == null) {
            throw badRequest("receiverId is required");
        }
        Handoff handoff = findForUpdate(principal, handoffId);
        requireSubmitter(handoff, principal);
        if (handoff.getStatus() != HandoffStatus.DRAFT
                && handoff.getStatus() != HandoffStatus.RETURNED) {
            throw conflict("Only a draft or returned handoff can be updated");
        }
        handoff.changeReceiver(activeReceiver(principal, receiverId));
        Handoff saved = handoffRepository.saveAndFlush(handoff);
        recordActivity(
                saved,
                activeActor(principal),
                "HANDOFF_RECEIVER_UPDATED",
                Map.of("handoffId", saved.getId().toString())
        );
        return response(saved);
    }

    @Transactional
    public HandoffResponse submit(
            CustomUserPrincipal principal,
            UUID handoffId) {
        Handoff visible = findVisible(principal, handoffId);
        incidentRepository.findByIdAndTeamIdForUpdate(
                        visible.getIncident().getId(),
                        principal.getTeamId())
                .orElseThrow(this::incidentNotFound);
        Handoff handoff = findForUpdate(principal, handoffId);
        requireSubmitter(handoff, principal);
        if (handoff.getStatus() != HandoffStatus.DRAFT
                && handoff.getStatus() != HandoffStatus.RETURNED) {
            throw conflict("Only a draft or returned handoff can be submitted");
        }
        activeReceiver(principal, handoff.getReceiver().getId());
        if (handoffRepository.existsByIncident_IdAndStatusAndIdNot(
                handoff.getIncident().getId(),
                HandoffStatus.SUBMITTED,
                handoff.getId())) {
            throw conflict("Another handoff is already submitted for this incident");
        }

        Incident incident = handoff.getIncident();
        IncidentRules.requireNotClosed(incident);
        CompletenessScoreResponse completeness = score(incident, principal.getTeamId());
        Map<String, Object> snapshot = createSnapshot(
                incident,
                principal.getTeamId(),
                completeness
        );
        AppUser actor = activeActor(principal);
        handoff.submit(completeness.score(), snapshot, Instant.now());
        Handoff saved = handoffRepository.saveAndFlush(handoff);
        handoffEventRepository.save(new HandoffEvent(
                saved,
                actor,
                HandoffEventType.SUBMITTED,
                null,
                snapshot
        ));
        recordActivity(
                saved,
                actor,
                "HANDOFF_SUBMITTED",
                Map.of("handoffId", saved.getId().toString(),
                        "completenessScore", completeness.score())
        );
        return response(saved);
    }

    @Transactional
    public HandoffResponse accept(
            CustomUserPrincipal principal,
            UUID handoffId,
            String comment) {
        Handoff handoff = findForUpdate(principal, handoffId);
        requireReceiver(handoff, principal);
        requireSubmitted(handoff);
        AppUser actor = activeActor(principal);
        handoff.accept(Instant.now());
        // Same transaction: the decision and the new owner are saved together or not at all.
        handoff.getIncident().changeOwner(handoff.getReceiver());
        Handoff saved = handoffRepository.saveAndFlush(handoff);
        handoffEventRepository.save(new HandoffEvent(
                saved,
                actor,
                HandoffEventType.ACCEPTED,
                normalizeOptional(comment),
                null
        ));
        recordActivity(
                saved,
                actor,
                "HANDOFF_ACCEPTED",
                Map.of("handoffId", saved.getId().toString())
        );
        return response(saved);
    }

    @Transactional
    public HandoffResponse returnToSubmitter(
            CustomUserPrincipal principal,
            UUID handoffId,
            String reason) {
        String normalizedReason = normalizeOptional(reason);
        if (normalizedReason == null) {
            throw badRequest("A return reason is required");
        }
        Handoff handoff = findForUpdate(principal, handoffId);
        requireReceiver(handoff, principal);
        requireSubmitted(handoff);
        AppUser actor = activeActor(principal);
        handoff.returnToSubmitter(Instant.now());
        Handoff saved = handoffRepository.saveAndFlush(handoff);
        handoffEventRepository.save(new HandoffEvent(
                saved,
                actor,
                HandoffEventType.RETURNED,
                normalizedReason,
                null
        ));
        recordActivity(
                saved,
                actor,
                "HANDOFF_RETURNED",
                Map.of("handoffId", saved.getId().toString())
        );
        return response(saved);
    }

    @Transactional(readOnly = true)
    public List<HandoffResponse> pendingForReceiver(CustomUserPrincipal principal) {
        return handoffRepository
                .findAllByReceiver_IdAndIncident_Team_IdAndStatusOrderBySubmittedAtDesc(
                        principal.getId(),
                        principal.getTeamId(),
                        HandoffStatus.SUBMITTED)
                .stream()
                .map(this::response)
                .toList();
    }

    private CompletenessScoreResponse score(Incident incident, UUID teamId) {
        List<InvestigationEntry> entries = investigationEntryRepository
                .findAllByIncident_IdAndIncident_Team_IdOrderByCreatedAtAscIdAsc(
                        incident.getId(),
                        teamId);
        List<Evidence> evidence = evidenceRepository
                .findAllByIncident_IdAndIncident_Team_IdOrderByCreatedAtAscIdAsc(
                        incident.getId(),
                        teamId);
        return completenessScorer.score(incident, entries, evidence);
    }

    private Map<String, Object> createSnapshot(
            Incident incident,
            UUID teamId,
            CompletenessScoreResponse completeness) {
        List<Map<String, Object>> entrySnapshots = new ArrayList<>();
        for (InvestigationEntry entry : investigationEntryRepository
                .findAllByIncident_IdAndIncident_Team_IdOrderByCreatedAtAscIdAsc(
                        incident.getId(),
                        teamId)) {
            Map<String, Object> snapshot = new LinkedHashMap<>();
            snapshot.put("id", entry.getId());
            snapshot.put("type", entry.getType().name());
            snapshot.put("content", entry.getContent());
            snapshot.put("outcome", entry.getOutcome());
            snapshot.put("author", entry.getAuthor().getFullName());
            snapshot.put("createdAt", entry.getCreatedAt().toString());
            entrySnapshots.add(snapshot);
        }

        List<Map<String, Object>> evidenceSnapshots = evidenceRepository
                .findAllByIncident_IdAndIncident_Team_IdOrderByCreatedAtAscIdAsc(
                        incident.getId(),
                        teamId)
                .stream()
                .map(item -> Map.<String, Object>of(
                        "id", item.getId(),
                        "filename", item.getOriginalFilename(),
                        "contentType", item.getDetectedContentType(),
                        "sizeBytes", item.getSizeBytes(),
                        "uploadedBy", item.getUploadedBy().getFullName(),
                        "createdAt", item.getCreatedAt().toString()
                ))
                .toList();

        Map<String, Object> incidentSnapshot = Map.of(
                "id", incident.getId(),
                "title", incident.getTitle(),
                "description", incident.getDescription(),
                "severity", incident.getSeverity().name(),
                "status", incident.getStatus().name(),
                "updatedAt", incident.getUpdatedAt().toString()
        );
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("incident", incidentSnapshot);
        snapshot.put("investigationEntries", entrySnapshots);
        snapshot.put("evidence", evidenceSnapshots);
        snapshot.put("completeness", completeness);
        return snapshot;
    }

    private HandoffResponse response(Handoff handoff) {
        List<HandoffEventResponse> events = handoffEventRepository
                .findAllByHandoff_IdOrderByCreatedAtAscIdAsc(handoff.getId())
                .stream()
                .map(HandoffEventResponse::from)
                .toList();
        return HandoffResponse.from(handoff, events);
    }

    private Handoff findVisible(CustomUserPrincipal principal, UUID handoffId) {
        return handoffRepository.findByIdAndIncident_Team_Id(
                        handoffId,
                        principal.getTeamId())
                .orElseThrow(this::handoffNotFound);
    }

    private Handoff findForUpdate(CustomUserPrincipal principal, UUID handoffId) {
        return handoffRepository.findByIdAndIncidentTeamIdForUpdate(
                        handoffId,
                        principal.getTeamId())
                .orElseThrow(this::handoffNotFound);
    }

    private Incident requireIncident(CustomUserPrincipal principal, UUID incidentId) {
        return incidentRepository.findByIdAndTeam_Id(
                        incidentId,
                        principal.getTeamId())
                .orElseThrow(this::incidentNotFound);
    }

    private AppUser activeActor(CustomUserPrincipal principal) {
        return appUserRepository.findById(principal.getId())
                .filter(AppUser::isActive)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED,
                        "Authentication required"
                ));
    }

    private AppUser activeReceiver(CustomUserPrincipal principal, UUID receiverId) {
        AppUser receiver = appUserRepository.findByIdAndTeam_IdForUpdate(
                        receiverId,
                        principal.getTeamId())
                .filter(AppUser::isActive)
                .orElseThrow(() -> badRequest(
                        "Receiver must be an active member of this team"));
        if (receiver.getId().equals(principal.getId())) {
            throw badRequest("A handoff receiver must differ from the submitter");
        }
        return receiver;
    }

    private void requireSubmitter(Handoff handoff, CustomUserPrincipal principal) {
        if (!handoff.getSubmittedBy().getId().equals(principal.getId())) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Only the submitter can update or submit this handoff"
            );
        }
    }

    private void requireReceiver(Handoff handoff, CustomUserPrincipal principal) {
        if (!handoff.getReceiver().getId().equals(principal.getId())) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Only the designated receiver can decide this handoff"
            );
        }
    }

    private void requireSubmitted(Handoff handoff) {
        if (handoff.getStatus() != HandoffStatus.SUBMITTED) {
            throw conflict("Only a submitted handoff can be decided");
        }
    }

    private void recordActivity(
            Handoff handoff,
            AppUser actor,
            String eventType,
            Map<String, Object> metadata) {
        activityService.recordIncidentEvent(
                handoff.getIncident().getId(),
                actor.getId(),
                eventType,
                metadata
        );
        activityService.recordAuditEvent(
                handoff.getIncident().getTeam().getId(),
                actor.getId(),
                eventType,
                "HANDOFF",
                handoff.getId(),
                metadata
        );
    }

    private String normalizeOptional(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private ResponseStatusException badRequest(String detail) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, detail);
    }

    private ResponseStatusException conflict(String detail) {
        return new ResponseStatusException(HttpStatus.CONFLICT, detail);
    }

    private ResponseStatusException incidentNotFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Incident not found");
    }

    private ResponseStatusException handoffNotFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Handoff not found");
    }
}
