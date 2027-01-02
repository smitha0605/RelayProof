package com.relayproof.handoff;

import com.relayproof.activity.service.ActivityService;
import com.relayproof.evidence.repository.EvidenceRepository;
import com.relayproof.handoff.entity.Handoff;
import com.relayproof.handoff.entity.HandoffStatus;
import com.relayproof.handoff.repository.HandoffEventRepository;
import com.relayproof.handoff.repository.HandoffRepository;
import com.relayproof.handoff.service.CompletenessScorer;
import com.relayproof.handoff.service.HandoffService;
import com.relayproof.identity.entity.AppUser;
import com.relayproof.identity.entity.Role;
import com.relayproof.identity.entity.Team;
import com.relayproof.identity.repository.AppUserRepository;
import com.relayproof.identity.security.CustomUserPrincipal;
import com.relayproof.incident.entity.Incident;
import com.relayproof.incident.repository.IncidentRepository;
import com.relayproof.investigation.repository.InvestigationEntryRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class HandoffAuthorizationTests {

    private HandoffRepository handoffRepository;
    private AppUserRepository appUserRepository;
    private ActivityService activityService;
    private HandoffService service;

    @BeforeEach
    void setUp() {
        handoffRepository = mock(HandoffRepository.class);
        HandoffEventRepository eventRepository = mock(HandoffEventRepository.class);
        IncidentRepository incidentRepository = mock(IncidentRepository.class);
        appUserRepository = mock(AppUserRepository.class);
        InvestigationEntryRepository entryRepository =
                mock(InvestigationEntryRepository.class);
        EvidenceRepository evidenceRepository = mock(EvidenceRepository.class);
        activityService = mock(ActivityService.class);
        service = new HandoffService(
                handoffRepository,
                eventRepository,
                incidentRepository,
                appUserRepository,
                entryRepository,
                evidenceRepository,
                new CompletenessScorer(),
                activityService
        );
    }

    @Test
    void onlyDesignatedReceiverCanAcceptSubmittedHandoff() {
        UUID teamId = UUID.randomUUID();
        UUID handoffId = UUID.randomUUID();
        UUID submitterId = UUID.randomUUID();
        UUID receiverId = UUID.randomUUID();
        Handoff handoff = handoff(submitterId, receiverId);
        handoff.submit(20, java.util.Map.of(), Instant.now());
        when(handoffRepository.findByIdAndIncidentTeamIdForUpdate(handoffId, teamId))
                .thenReturn(Optional.of(handoff));

        ResponseStatusException denied = assertThrows(
                ResponseStatusException.class,
                () -> service.accept(principal(UUID.randomUUID(), teamId), handoffId, null)
        );

        assertEquals(HttpStatus.FORBIDDEN, denied.getStatusCode());
        verify(appUserRepository, never()).findById(receiverId);
        verify(activityService, never()).recordIncidentEvent(
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any()
        );
    }

    @Test
    void onlySubmittedHandoffCanBeAccepted() {
        UUID teamId = UUID.randomUUID();
        UUID handoffId = UUID.randomUUID();
        UUID receiverId = UUID.randomUUID();
        Handoff handoff = handoff(UUID.randomUUID(), receiverId);
        when(handoffRepository.findByIdAndIncidentTeamIdForUpdate(handoffId, teamId))
                .thenReturn(Optional.of(handoff));

        ResponseStatusException conflict = assertThrows(
                ResponseStatusException.class,
                () -> service.accept(principal(receiverId, teamId), handoffId, null)
        );

        assertEquals(HttpStatus.CONFLICT, conflict.getStatusCode());
    }

    @Test
    void acceptingMakesTheReceiverTheIncidentOwner() {
        UUID teamId = UUID.randomUUID();
        UUID handoffId = UUID.randomUUID();
        UUID receiverId = UUID.randomUUID();
        Incident incident = mock(Incident.class);
        when(incident.getId()).thenReturn(UUID.randomUUID());
        AppUser submitter = mock(AppUser.class);
        AppUser receiver = mock(AppUser.class);
        when(receiver.getId()).thenReturn(receiverId);
        when(receiver.isActive()).thenReturn(true);
        Team team = mock(Team.class);
        when(team.getId()).thenReturn(teamId);
        when(receiver.getTeam()).thenReturn(team);
        when(incident.getTeam()).thenReturn(team);
        Handoff handoff = new Handoff(incident, submitter, receiver);
        // The database normally assigns the id.
        ReflectionTestUtils.setField(handoff, "id", handoffId);
        handoff.submit(20, java.util.Map.of(), Instant.now());
        when(handoffRepository.findByIdAndIncidentTeamIdForUpdate(handoffId, teamId))
                .thenReturn(Optional.of(handoff));
        when(handoffRepository.saveAndFlush(handoff)).thenReturn(handoff);
        when(appUserRepository.findById(receiverId)).thenReturn(Optional.of(receiver));

        service.accept(principal(receiverId, teamId), handoffId, null);

        verify(incident).changeOwner(receiver);
    }

    @Test
    void acceptedHandoffDoesNotMutateIncidentStatus() {
        Incident incident = mock(Incident.class);
        Handoff handoff = new Handoff(
                incident,
                mock(AppUser.class),
                mock(AppUser.class)
        );

        handoff.accept(Instant.now());

        assertEquals(HandoffStatus.ACCEPTED, handoff.getStatus());
        verify(incident, never()).setStatus(org.mockito.ArgumentMatchers.any());
    }

    private Handoff handoff(UUID submitterId, UUID receiverId) {
        AppUser submitter = mock(AppUser.class);
        when(submitter.getId()).thenReturn(submitterId);
        AppUser receiver = mock(AppUser.class);
        when(receiver.getId()).thenReturn(receiverId);
        return new Handoff(mock(Incident.class), submitter, receiver);
    }

    private CustomUserPrincipal principal(UUID userId, UUID teamId) {
        AppUser user = mock(AppUser.class);
        Team team = mock(Team.class);
        when(user.getId()).thenReturn(userId);
        when(user.getTeam()).thenReturn(team);
        when(team.getId()).thenReturn(teamId);
        when(user.getFullName()).thenReturn("Test User");
        when(user.getEmail()).thenReturn("test@example.test");
        when(user.getPasswordHash()).thenReturn("not-a-real-hash");
        when(user.getRole()).thenReturn(Role.ENGINEER);
        when(user.isActive()).thenReturn(true);
        return new CustomUserPrincipal(user);
    }
}
