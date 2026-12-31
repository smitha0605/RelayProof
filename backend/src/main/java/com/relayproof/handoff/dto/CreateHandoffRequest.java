package com.relayproof.handoff.dto;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record CreateHandoffRequest(@NotNull UUID receiverId) {
}
