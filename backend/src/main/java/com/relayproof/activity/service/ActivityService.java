package com.relayproof.activity.service;

import com.relayproof.activity.dto.ActivityEventResponse;
import com.relayproof.activity.dto.AuditEventResponse;
import com.relayproof.activity.entity.ActivityEvent;
import com.relayproof.activity.entity.AuditEvent;
import com.relayproof.activity.repository.ActivityEventRepository;
import com.relayproof.activity.repository.AuditEventRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class ActivityService {

    private final ActivityEventRepository activityEventRepository;
    private final AuditEventRepository auditEventRepository;

    public ActivityService(
            ActivityEventRepository activityEventRepository,
            AuditEventRepository auditEventRepository) {
        this.activityEventRepository = activityEventRepository;
        this.auditEventRepository = auditEventRepository;
    }

    @Transactional
    public void recordIncidentEvent(
            UUID incidentId,
            UUID actorId,
            String eventType,
            Map<String, Object> safeMetadata) {
        activityEventRepository.save(new ActivityEvent(
                incidentId,
                actorId,
                eventType,
                safeMetadata
        ));
    }

    @Transactional
    public void recordAuditEvent(
            UUID teamId,
            UUID actorId,
            String action,
            String entityType,
            UUID entityId,
            Map<String, Object> safeMetadata) {
        auditEventRepository.save(new AuditEvent(
                teamId,
                actorId,
                action,
                entityType,
                entityId,
                safeMetadata
        ));
    }

    @Transactional(readOnly = true)
    public List<ActivityEventResponse> getIncidentTimeline(UUID incidentId) {
        return activityEventRepository
                .findAllByIncidentIdOrderByCreatedAtAscIdAsc(incidentId)
                .stream()
                .map(ActivityEventResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public Page<AuditEventResponse> getAuditEvents(UUID teamId, Pageable pageable) {
        return auditEventRepository.findAllByTeamIdOrderByCreatedAtDesc(teamId, pageable)
                .map(AuditEventResponse::from);
    }
}
