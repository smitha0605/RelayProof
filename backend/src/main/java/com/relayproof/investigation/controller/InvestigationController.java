package com.relayproof.investigation.controller;

import com.relayproof.identity.security.CustomUserPrincipal;
import com.relayproof.investigation.dto.CreateInvestigationEntryRequest;
import com.relayproof.investigation.dto.InvestigationEntryResponse;
import com.relayproof.investigation.service.InvestigationService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/incidents/{incidentId}/investigation-entries")
public class InvestigationController {

    private final InvestigationService investigationService;

    public InvestigationController(InvestigationService investigationService) {
        this.investigationService = investigationService;
    }

    @GetMapping
    public List<InvestigationEntryResponse> list(
            @PathVariable UUID incidentId,
            Authentication authentication) {
        return investigationService.list(
                (CustomUserPrincipal) authentication.getPrincipal(),
                incidentId
        );
    }

    @PostMapping
    public ResponseEntity<InvestigationEntryResponse> add(
            @PathVariable UUID incidentId,
            @Valid @RequestBody CreateInvestigationEntryRequest request,
            Authentication authentication) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(investigationService.add(
                        (CustomUserPrincipal) authentication.getPrincipal(),
                        incidentId,
                        request
                ));
    }
}
