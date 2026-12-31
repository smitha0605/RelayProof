package com.relayproof.identity.dto;

import com.relayproof.identity.entity.Role;
import com.relayproof.identity.security.CustomUserPrincipal;

import java.util.UUID;

public record AuthenticationResponse(
        UUID id,
        UUID teamId,
        String fullName,
        String email,
        Role role,
        boolean mustChangePassword
) {

    public static AuthenticationResponse from(CustomUserPrincipal principal) {
        return new AuthenticationResponse(
                principal.getId(),
                principal.getTeamId(),
                principal.getFullName(),
                principal.getUsername(),
                principal.getRole(),
                principal.isMustChangePassword()
        );
    }
}