package com.relayproof.incident.controller;

import com.relayproof.identity.security.CustomUserPrincipal;
import com.relayproof.incident.dto.CreateIncidentRequest;
import com.relayproof.incident.dto.IncidentResponse;
import com.relayproof.incident.dto.UpdateIncidentRequest;
import com.relayproof.incident.entity.IncidentSeverity;
import com.relayproof.incident.entity.IncidentStatus;
import com.relayproof.incident.service.IncidentService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@Validated
@RestController
@RequestMapping("/api/v1/incidents")
public class IncidentController {

    private final IncidentService incidentService;

    public IncidentController(IncidentService incidentService) {
        this.incidentService = incidentService;
    }

    @GetMapping
    public Page<IncidentResponse> list(
            Authentication authentication,
            @RequestParam(required = false) IncidentStatus status,
            @RequestParam(required = false) IncidentSeverity severity,
            @RequestParam(required = false) @Size(max = 100) String q,
            @PageableDefault(size = 20, sort = "updatedAt", direction = Sort.Direction.DESC)
            Pageable pageable) {
        return incidentService.list(
                (CustomUserPrincipal) authentication.getPrincipal(),
                status,
                severity,
                q,
                pageable
        );
    }

    @PostMapping
    public ResponseEntity<IncidentResponse> create(
            @Valid @RequestBody CreateIncidentRequest request,
            Authentication authentication) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(incidentService.create(
                        (CustomUserPrincipal) authentication.getPrincipal(),
                        request
                ));
    }

    @GetMapping("/{incidentId}")
    public IncidentResponse get(
            @PathVariable UUID incidentId,
            Authentication authentication) {
        return incidentService.get(
                (CustomUserPrincipal) authentication.getPrincipal(),
                incidentId
        );
    }

    @PatchMapping("/{incidentId}")
    public IncidentResponse update(
            @PathVariable UUID incidentId,
            @Valid @RequestBody UpdateIncidentRequest request,
            Authentication authentication) {
        return incidentService.update(
                (CustomUserPrincipal) authentication.getPrincipal(),
                incidentId,
                request
        );
    }
}
