package com.relayproof.identity.dto;

import com.relayproof.identity.entity.Role;
import jakarta.validation.constraints.Size;

public record UpdateUserRequest(
        @Size(max = 120)
        String fullName,

        Role role,

        Boolean active
) {
}
