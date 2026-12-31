package com.relayproof.identity.dto;

import com.relayproof.identity.entity.AppUser;
import com.relayproof.identity.entity.Role;

import java.util.UUID;

public record TeamMemberResponse(UUID id, String fullName, String email, Role role) {

    public static TeamMemberResponse from(AppUser user) {
        return new TeamMemberResponse(
                user.getId(),
                user.getFullName(),
                user.getEmail(),
                user.getRole()
        );
    }
}
