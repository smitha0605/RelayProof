package com.relayproof.handoff.dto;

public record CompletenessCriterion(
        String key,
        String label,
        int achievedPoints,
        int maximumPoints,
        String missingInformation) {
}
