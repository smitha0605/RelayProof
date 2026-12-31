package com.relayproof.handoff.service;

import com.relayproof.evidence.entity.Evidence;
import com.relayproof.handoff.dto.CompletenessCriterion;
import com.relayproof.handoff.dto.CompletenessScoreResponse;
import com.relayproof.incident.entity.Incident;
import com.relayproof.investigation.entity.InvestigationEntry;
import com.relayproof.investigation.entity.InvestigationEntryType;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class CompletenessScorer {

    public CompletenessScoreResponse score(
            Incident incident,
            List<InvestigationEntry> entries,
            List<Evidence> evidence) {
        List<CompletenessCriterion> criteria = List.of(
                criterion(
                        "incident_description",
                        "Incident description",
                        20,
                        incident.getDescription() != null
                                && !incident.getDescription().isBlank(),
                        "Add a clear incident description."
                ),
                criterion(
                        "finding",
                        "Finding",
                        20,
                        contains(entries, InvestigationEntryType.FINDING, false),
                        "Record at least one finding."
                ),
                criterion(
                        "hypothesis",
                        "Hypothesis",
                        10,
                        contains(entries, InvestigationEntryType.HYPOTHESIS, false),
                        "Record at least one hypothesis."
                ),
                criterion(
                        "attempt_with_outcome",
                        "Attempt with outcome",
                        20,
                        contains(entries, InvestigationEntryType.ATTEMPT, true),
                        "Record an attempt and its outcome."
                ),
                criterion(
                        "evidence",
                        "Evidence",
                        15,
                        !evidence.isEmpty(),
                        "Attach at least one evidence file."
                ),
                criterion(
                        "next_step",
                        "Next step",
                        15,
                        contains(entries, InvestigationEntryType.NEXT_STEP, false),
                        "Record at least one next step."
                )
        );
        int score = criteria.stream()
                .mapToInt(CompletenessCriterion::achievedPoints)
                .sum();
        return new CompletenessScoreResponse(score, score < 100, criteria);
    }

    private CompletenessCriterion criterion(
            String key,
            String label,
            int points,
            boolean present,
            String missingInformation) {
        return new CompletenessCriterion(
                key,
                label,
                present ? points : 0,
                points,
                present ? null : missingInformation
        );
    }

    private boolean contains(
            List<InvestigationEntry> entries,
            InvestigationEntryType type,
            boolean requiresOutcome) {
        return entries.stream().anyMatch(entry ->
                entry.getType() == type
                        && (!requiresOutcome
                        || (entry.getOutcome() != null && !entry.getOutcome().isBlank()))
        );
    }
}
