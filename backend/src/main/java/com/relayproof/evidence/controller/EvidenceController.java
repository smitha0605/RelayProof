package com.relayproof.evidence.controller;

import com.relayproof.evidence.dto.EvidenceResponse;
import com.relayproof.evidence.service.EvidenceService;
import com.relayproof.identity.security.CustomUserPrincipal;
import jakarta.validation.constraints.NotNull;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

@Validated
@RestController
@RequestMapping("/api/v1")
public class EvidenceController {

    private final EvidenceService evidenceService;

    public EvidenceController(EvidenceService evidenceService) {
        this.evidenceService = evidenceService;
    }

    @GetMapping("/incidents/{incidentId}/evidence")
    public List<EvidenceResponse> list(
            @PathVariable UUID incidentId,
            Authentication authentication) {
        return evidenceService.list(
                (CustomUserPrincipal) authentication.getPrincipal(),
                incidentId
        );
    }

    @PostMapping(
            value = "/incidents/{incidentId}/evidence",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE
    )
    public ResponseEntity<EvidenceResponse> upload(
            @PathVariable UUID incidentId,
            @RequestPart("file") @NotNull MultipartFile file,
            Authentication authentication) {
        EvidenceResponse response = evidenceService.upload(
                (CustomUserPrincipal) authentication.getPrincipal(),
                incidentId,
                file
        );
        return ResponseEntity.status(201).body(response);
    }

    @GetMapping("/evidence/{evidenceId}/download")
    public ResponseEntity<ByteArrayResource> download(
            @PathVariable UUID evidenceId,
            Authentication authentication) {
        EvidenceService.EvidenceDownload file = evidenceService.download(
                (CustomUserPrincipal) authentication.getPrincipal(),
                evidenceId
        );
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(file.contentType()))
                .contentLength(file.contents().length)
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment()
                                .filename(file.filename(), StandardCharsets.UTF_8)
                                .build()
                                .toString()
                )
                .body(new ByteArrayResource(file.contents()));
    }
}
