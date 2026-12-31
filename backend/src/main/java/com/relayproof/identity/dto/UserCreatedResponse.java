package com.relayproof.identity.dto;

import com.relayproof.identity.entity.Role;

import java.time.Instant;
import java.util.UUID;

public record UserCreatedResponse(
        UUID id,
        UUID teamId,
        String fullName,
        String email,
        Role role,
        boolean active,
        boolean mustChangePassword,
        Instant createdAt,
        String temporaryPassword
) {
}
