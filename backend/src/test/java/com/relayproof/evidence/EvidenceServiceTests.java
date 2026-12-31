package com.relayproof.evidence;

import com.relayproof.activity.service.ActivityService;
import com.relayproof.evidence.dto.EvidenceResponse;
import com.relayproof.evidence.entity.Evidence;
import com.relayproof.evidence.repository.EvidenceRepository;
import com.relayproof.evidence.service.EvidenceService;
import com.relayproof.evidence.service.PrivateFileStorage;
import com.relayproof.identity.entity.AppUser;
import com.relayproof.identity.entity.Role;
import com.relayproof.identity.entity.Team;
import com.relayproof.identity.repository.AppUserRepository;
import com.relayproof.identity.security.CustomUserPrincipal;
import com.relayproof.incident.entity.Incident;
import com.relayproof.incident.entity.IncidentStatus;
import com.relayproof.incident.repository.IncidentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;
import java.util.UUID;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class EvidenceServiceTests {

    private EvidenceRepository evidenceRepository;
    private IncidentRepository incidentRepository;
    private AppUserRepository appUserRepository;
    private PrivateFileStorage storage;
    private EvidenceService service;
    private CustomUserPrincipal principal;
    private Incident incident;
    private UUID incidentId;
    private UUID userId;
    private UUID teamId;
    private EvidenceProperties properties;

    @BeforeEach
    void setUp() {
        evidenceRepository = mock(EvidenceRepository.class);
        incidentRepository = mock(IncidentRepository.class);
        appUserRepository = mock(AppUserRepository.class);
        storage = mock(PrivateFileStorage.class);
        ActivityService activityService = mock(ActivityService.class);
        properties = new EvidenceProperties();
        properties.setMaxBytes(1024);
        incidentId = UUID.randomUUID();
        userId = UUID.randomUUID();
        teamId = UUID.randomUUID();
        incident = mock(Incident.class);
        when(incident.getId()).thenReturn(incidentId);
        when(incidentRepository.findByIdAndTeam_Id(incidentId, teamId))
                .thenReturn(Optional.of(incident));

        Team team = mock(Team.class);
        when(team.getId()).thenReturn(teamId);
        AppUser user = mock(AppUser.class);
        when(user.getId()).thenReturn(userId);
        when(user.getTeam()).thenReturn(team);
        when(user.getFullName()).thenReturn("Engineer");
        when(user.getRole()).thenReturn(Role.ENGINEER);
        when(user.isActive()).thenReturn(true);
        when(user.isMustChangePassword()).thenReturn(false);
        when(user.getEmail()).thenReturn("engineer@example.test");
        when(user.getPasswordHash()).thenReturn("not-a-real-hash");
        when(appUserRepository.findById(userId)).thenReturn(Optional.of(user));
        principal = new CustomUserPrincipal(user);
        when(evidenceRepository.saveAndFlush(any(Evidence.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        service = new EvidenceService(
                evidenceRepository,
                incidentRepository,
                appUserRepository,
                storage,
                properties,
                activityService
        );
    }

    @Test
    void rejectsContentThatDoesNotMatchItsAllowedExtension() {
        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> service.upload(principal, incidentId, file("capture.pdf", "not a pdf"))
        );

        assertEquals(HttpStatus.UNSUPPORTED_MEDIA_TYPE, exception.getStatusCode());
        verify(storage, never()).store(anyString(), any());
    }

    @Test
    void rejectsPathManipulationFilenamesBeforeWritingFiles() {
        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> service.upload(
                        principal,
                        incidentId,
                        file("..\\secret.pdf", "%PDF-1.7")
                )
        );

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
        verify(storage, never()).store(anyString(), any());
    }

    @Test
    void enforcesConfiguredFileSizeBeforeWritingFiles() {
        properties.setMaxBytes(4);
        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> service.upload(
                        principal,
                        incidentId,
                        file("capture.pdf", "%PDF-1.7")
                )
        );

        assertEquals(HttpStatus.CONTENT_TOO_LARGE, exception.getStatusCode());
        verify(storage, never()).store(anyString(), any());
    }

    @Test
    void acceptedPdfReturnsOnlyPublicMetadataAndStoresUnderGeneratedKey() {
        byte[] content = "%PDF-1.7 synthetic".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        UUID evidenceId = UUID.randomUUID();
        Evidence saved = mock(Evidence.class);
        AppUser uploader = mock(AppUser.class);
        when(uploader.getId()).thenReturn(userId);
        when(saved.getId()).thenReturn(evidenceId);
        when(saved.getIncident()).thenReturn(incident);
        when(saved.getUploadedBy()).thenReturn(uploader);
        when(saved.getOriginalFilename()).thenReturn("capture.pdf");
        when(saved.getDetectedContentType()).thenReturn("application/pdf");
        when(saved.getSizeBytes()).thenReturn((long) content.length);
        when(saved.getCreatedAt()).thenReturn(Instant.now());
        when(evidenceRepository.saveAndFlush(any(Evidence.class))).thenReturn(saved);

        EvidenceResponse response = service.upload(
                principal,
                incidentId,
                new MockMultipartFile("file", "capture.pdf", "text/plain", content)
        );

        assertEquals(incidentId, response.incidentId());
        assertEquals("capture.pdf", response.originalFilename());
        assertEquals("application/pdf", response.detectedContentType());
        assertEquals(content.length, response.sizeBytes());
        assertEquals(userId, response.uploadedBy());
        verify(storage).store(anyString(), eq(content));
    }

    @Test
    void downloadCannotCrossTeamBoundaries() {
        UUID evidenceId = UUID.randomUUID();
        when(evidenceRepository.findByIdAndIncident_Team_Id(evidenceId, teamId))
                .thenReturn(Optional.empty());

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> service.download(principal, evidenceId)
        );

        assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());
        verify(storage, never()).read(anyString());
    }

    @Test
    void refusesToServeAFileThatNoLongerMatchesItsChecksum() {
        UUID evidenceId = UUID.randomUUID();
        Evidence stored = mock(Evidence.class);
        when(stored.getStorageKey()).thenReturn("key");
        when(stored.getSha256()).thenReturn("0".repeat(64));
        when(evidenceRepository.findByIdAndIncident_Team_Id(evidenceId, teamId))
                .thenReturn(Optional.of(stored));
        when(storage.read("key")).thenReturn(new byte[]{1, 2, 3});

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> service.download(principal, evidenceId)
        );

        assertEquals(HttpStatus.CONFLICT, exception.getStatusCode());
    }

    @Test
    void closedIncidentRejectsNewEvidence() {
        when(incident.getStatus()).thenReturn(IncidentStatus.CLOSED);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> service.upload(principal, incidentId, file("notes.txt", "text"))
        );

        assertEquals(HttpStatus.CONFLICT, exception.getStatusCode());
        verify(storage, never()).store(anyString(), any());
    }

    private MockMultipartFile file(String name, String content) {
        return new MockMultipartFile(
                "file",
                name,
                "application/octet-stream",
                content.getBytes(java.nio.charset.StandardCharsets.US_ASCII)
        );
    }
}
