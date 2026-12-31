package com.relayproof.handoff.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ReturnHandoffRequest(
        @NotBlank @Size(max = 4000) String reason) {
}
