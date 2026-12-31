package com.relayproof.identity.dto;

import com.relayproof.identity.entity.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.Locale;

public record CreateUserRequest(
        @NotBlank
        @Size(max = 120)
        String fullName,

        @NotBlank
        @Email
        @Size(max = 255)
        String email,

        @NotNull
        Role role,

        @Size(min = 12, max = 72)
        String temporaryPassword
) {
    public CreateUserRequest {
        if (fullName != null) {
            fullName = fullName.trim();
        }
        if (email != null) {
            email = email.trim().toLowerCase(Locale.ROOT);
        }
    }
}
