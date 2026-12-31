package com.relayproof.handoff.dto;

import java.util.List;

public record CompletenessScoreResponse(
        int score,
        boolean warning,
        List<CompletenessCriterion> criteria) {
}
