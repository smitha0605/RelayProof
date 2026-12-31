package com.relayproof.evidence.service;

import com.relayproof.activity.service.ActivityService;
import com.relayproof.evidence.EvidenceProperties;
import com.relayproof.evidence.dto.EvidenceResponse;
import com.relayproof.evidence.entity.Evidence;
import com.relayproof.evidence.repository.EvidenceRepository;
import com.relayproof.identity.entity.AppUser;
import com.relayproof.identity.repository.AppUserRepository;
import com.relayproof.identity.security.CustomUserPrincipal;
import com.relayproof.incident.entity.Incident;
import com.relayproof.incident.repository.IncidentRepository;
import com.relayproof.incident.service.IncidentRules;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
public class EvidenceService {

    private final EvidenceRepository evidenceRepository;
    private final IncidentRepository incidentRepository;
    private final AppUserRepository appUserRepository;
    private final PrivateFileStorage storage;
    private final EvidenceProperties properties;
    private final ActivityService activityService;

    public EvidenceService(
            EvidenceRepository evidenceRepository,
            IncidentRepository incidentRepository,
            AppUserRepository appUserRepository,
            PrivateFileStorage storage,
            EvidenceProperties properties,
            ActivityService activityService) {
        this.evidenceRepository = evidenceRepository;
        this.incidentRepository = incidentRepository;
        this.appUserRepository = appUserRepository;
        this.storage = storage;
        this.properties = properties;
        this.activityService = activityService;
    }

    @Transactional(readOnly = true)
    public List<EvidenceResponse> list(
            CustomUserPrincipal principal,
            UUID incidentId) {
        requireIncident(principal, incidentId);
        return evidenceRepository
                .findAllByIncident_IdAndIncident_Team_IdOrderByCreatedAtAscIdAsc(
                        incidentId,
                        principal.getTeamId()
                )
                .stream()
                .map(EvidenceResponse::from)
                .toList();
    }

    @Transactional
    public EvidenceResponse upload(
            CustomUserPrincipal principal,
            UUID incidentId,
            MultipartFile file) {
        Incident incident = requireIncident(principal, incidentId);
        IncidentRules.requireNotClosed(incident);
        AppUser uploader = appUserRepository.findById(principal.getId())
                .filter(AppUser::isActive)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED,
                        "Authentication required"
                ));

        if (file == null || file.isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "An empty evidence file is not allowed"
            );
        }
        if (file.getSize() > properties.getMaxBytes()) {
            throw new ResponseStatusException(
                    HttpStatus.CONTENT_TOO_LARGE,
                    "Evidence exceeds the configured size limit"
            );
        }

        String filename = displayFilename(file.getOriginalFilename());
        byte[] contents = readBytes(file);
        if (contents.length > properties.getMaxBytes()) {
            throw new ResponseStatusException(
                    HttpStatus.CONTENT_TOO_LARGE,
                    "Evidence exceeds the configured size limit"
            );
        }
        String contentType = detectContentType(filename, contents);
        String storageKey = UUID.randomUUID().toString();

        storage.store(storageKey, contents);
        registerRollbackCleanup(storageKey);

        try {
            Evidence evidence = evidenceRepository.saveAndFlush(new Evidence(
                    incident,
                    uploader,
                    filename,
                    storageKey,
                    contentType,
                    contents.length,
                    sha256(contents)
            ));
            activityService.recordIncidentEvent(
                    incidentId,
                    uploader.getId(),
                    "EVIDENCE_UPLOADED",
                    Map.of("evidenceId", evidence.getId().toString())
            );
            activityService.recordAuditEvent(
                    principal.getTeamId(),
                    uploader.getId(),
                    "EVIDENCE_UPLOADED",
                    "EVIDENCE",
                    evidence.getId(),
                    Map.of(
                            "sizeBytes", evidence.getSizeBytes(),
                            "contentType", evidence.getDetectedContentType()
                    )
            );
            return EvidenceResponse.from(evidence);
        } catch (RuntimeException exception) {
            storage.delete(storageKey);
            throw exception;
        }
    }

    @Transactional
    public EvidenceDownload download(
            CustomUserPrincipal principal,
            UUID evidenceId) {
        Evidence evidence = evidenceRepository
                .findByIdAndIncident_Team_Id(evidenceId, principal.getTeamId())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Evidence not found"
                ));
        byte[] contents = storage.read(evidence.getStorageKey());
        if (evidence.getSha256() != null && !evidence.getSha256().equals(sha256(contents))) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Evidence failed its integrity check and was not downloaded"
            );
        }
        activityService.recordAuditEvent(
                principal.getTeamId(),
                principal.getId(),
                "EVIDENCE_DOWNLOADED",
                "EVIDENCE",
                evidence.getId(),
                Map.of()
        );
        return new EvidenceDownload(
                evidence.getOriginalFilename(),
                evidence.getDetectedContentType(),
                contents
        );
    }

    private String sha256(byte[] contents) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(contents));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available", exception);
        }
    }

    private Incident requireIncident(
            CustomUserPrincipal principal,
            UUID incidentId) {
        return incidentRepository.findByIdAndTeam_Id(
                        incidentId,
                        principal.getTeamId()
                )
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Incident not found"
                ));
    }

    private String displayFilename(String originalFilename) {
        if (originalFilename == null
                || originalFilename.isBlank()
                || originalFilename.contains("/")
                || originalFilename.contains("\\")
                || originalFilename.chars().anyMatch(Character::isISOControl)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Invalid evidence filename"
            );
        }
        String filename = originalFilename.trim();
        if (filename.length() > 255) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Evidence filename is too long"
            );
        }
        return filename;
    }

    private String detectContentType(String filename, byte[] contents) {
        String extension = filename.substring(filename.lastIndexOf('.') + 1)
                .toLowerCase(Locale.ROOT);
        return switch (extension) {
            case "pdf" -> hasPrefix(contents, "%PDF-".getBytes(StandardCharsets.US_ASCII))
                    ? "application/pdf"
                    : invalidFileType();
            case "png" -> hasPrefix(contents, new byte[]{
                    (byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A
            }) ? "image/png" : invalidFileType();
            case "jpg", "jpeg" -> hasPrefix(contents, new byte[]{
                    (byte) 0xFF, (byte) 0xD8, (byte) 0xFF
            }) ? "image/jpeg" : invalidFileType();
            case "txt", "log" -> isUtf8Text(contents)
                    ? "text/plain"
                    : invalidFileType();
            case "csv" -> isUtf8Text(contents)
                    ? "text/csv"
                    : invalidFileType();
            default -> invalidFileType();
        };
    }

    private boolean hasPrefix(byte[] contents, byte[] prefix) {
        if (contents.length < prefix.length) {
            return false;
        }
        for (int index = 0; index < prefix.length; index++) {
            if (contents[index] != prefix[index]) {
                return false;
            }
        }
        return true;
    }

    private boolean isUtf8Text(byte[] contents) {
        if (contents.length == 0) {
            return false;
        }
        for (byte value : contents) {
            if (value == 0) {
                return false;
            }
        }
        try {
            StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(contents));
            return true;
        } catch (CharacterCodingException exception) {
            return false;
        }
    }

    private byte[] readBytes(MultipartFile file) {
        try {
            return file.getBytes();
        } catch (IOException exception) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Evidence file could not be read"
            );
        }
    }

    private String invalidFileType() {
        throw new ResponseStatusException(
                HttpStatus.UNSUPPORTED_MEDIA_TYPE,
                "Evidence file extension or detected content type is not allowed"
        );
    }

    private void registerRollbackCleanup(String storageKey) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(
                    new TransactionSynchronization() {
                        @Override
                        public void afterCompletion(int status) {
                            if (status != STATUS_COMMITTED) {
                                storage.delete(storageKey);
                            }
                        }
                    }
            );
        }
    }

    public record EvidenceDownload(
            String filename,
            String contentType,
            byte[] contents) {
    }
}
