package com.relayproof.handoff.controller;

import com.relayproof.handoff.dto.AcceptHandoffRequest;
import com.relayproof.handoff.dto.CompletenessScoreResponse;
import com.relayproof.handoff.dto.CreateHandoffRequest;
import com.relayproof.handoff.dto.HandoffResponse;
import com.relayproof.handoff.dto.ReturnHandoffRequest;
import com.relayproof.handoff.dto.UpdateHandoffRequest;
import com.relayproof.handoff.service.HandoffService;
import com.relayproof.identity.security.CustomUserPrincipal;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
public class HandoffController {

    private final HandoffService handoffService;

    public HandoffController(HandoffService handoffService) {
        this.handoffService = handoffService;
    }

    @GetMapping("/incidents/{incidentId}/handoffs")
    public List<HandoffResponse> listForIncident(
            @PathVariable UUID incidentId,
            Authentication authentication) {
        return handoffService.listForIncident(principal(authentication), incidentId);
    }

    @PostMapping("/incidents/{incidentId}/handoffs")
    public ResponseEntity<HandoffResponse> create(
            @PathVariable UUID incidentId,
            @Valid @RequestBody CreateHandoffRequest request,
            Authentication authentication) {
        HandoffResponse created = handoffService.create(
                principal(authentication),
                incidentId,
                request.receiverId()
        );
        return ResponseEntity.status(201).body(created);
    }

    @GetMapping("/handoffs/{handoffId}")
    public HandoffResponse get(
            @PathVariable UUID handoffId,
            Authentication authentication) {
        return handoffService.get(principal(authentication), handoffId);
    }

    @PatchMapping("/handoffs/{handoffId}")
    public HandoffResponse update(
            @PathVariable UUID handoffId,
            @Valid @RequestBody UpdateHandoffRequest request,
            Authentication authentication) {
        return handoffService.updateReceiver(
                principal(authentication),
                handoffId,
                request.receiverId()
        );
    }

    @GetMapping("/handoffs/{handoffId}/completeness")
    public CompletenessScoreResponse completeness(
            @PathVariable UUID handoffId,
            Authentication authentication) {
        return handoffService.getCompleteness(principal(authentication), handoffId);
    }

    @PostMapping("/handoffs/{handoffId}/submit")
    public HandoffResponse submit(
            @PathVariable UUID handoffId,
            Authentication authentication) {
        return handoffService.submit(principal(authentication), handoffId);
    }

    @PostMapping("/handoffs/{handoffId}/accept")
    public HandoffResponse accept(
            @PathVariable UUID handoffId,
            @RequestBody(required = false) @Valid AcceptHandoffRequest request,
            Authentication authentication) {
        return handoffService.accept(
                principal(authentication),
                handoffId,
                request == null ? null : request.comment()
        );
    }

    @PostMapping("/handoffs/{handoffId}/return")
    public HandoffResponse returnToSubmitter(
            @PathVariable UUID handoffId,
            @Valid @RequestBody ReturnHandoffRequest request,
            Authentication authentication) {
        return handoffService.returnToSubmitter(
                principal(authentication),
                handoffId,
                request.reason()
        );
    }

    private CustomUserPrincipal principal(Authentication authentication) {
        return (CustomUserPrincipal) authentication.getPrincipal();
    }
}
