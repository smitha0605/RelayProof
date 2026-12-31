package com.relayproof.handoff.dto;

import jakarta.validation.constraints.Size;

public record AcceptHandoffRequest(@Size(max = 4000) String comment) {
}
