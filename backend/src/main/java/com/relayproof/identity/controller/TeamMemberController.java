package com.relayproof.identity.controller;

import com.relayproof.identity.dto.TeamMemberResponse;
import com.relayproof.identity.security.CustomUserPrincipal;
import com.relayproof.identity.service.IdentityService;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/team-members")
public class TeamMemberController {

    private final IdentityService identityService;

    public TeamMemberController(IdentityService identityService) {
        this.identityService = identityService;
    }

    @GetMapping
    public List<TeamMemberResponse> list(Authentication authentication) {
        return identityService.listActiveTeamMembers(
                (CustomUserPrincipal) authentication.getPrincipal()
        );
    }
}
