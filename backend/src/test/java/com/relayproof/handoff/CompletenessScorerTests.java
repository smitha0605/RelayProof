package com.relayproof.handoff;

import com.relayproof.evidence.entity.Evidence;
import com.relayproof.handoff.dto.CompletenessScoreResponse;
import com.relayproof.handoff.service.CompletenessScorer;
import com.relayproof.identity.entity.AppUser;
import com.relayproof.identity.entity.Team;
import com.relayproof.incident.entity.Incident;
import com.relayproof.incident.entity.IncidentSeverity;
import com.relayproof.investigation.entity.InvestigationEntry;
import com.relayproof.investigation.entity.InvestigationEntryType;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CompletenessScorerTests {

    private final CompletenessScorer scorer = new CompletenessScorer();

    @Test
    void emptyInvestigationEarnsOnlyIncidentDescriptionPoints() {
        Incident incident = incident("Incident details");

        CompletenessScoreResponse result = scorer.score(incident, List.of(), List.of());

        assertEquals(20, result.score());
        assertTrue(result.warning());
        assertEquals(6, result.criteria().size());
        assertEquals(20, result.criteria().get(0).achievedPoints());
        assertTrue(result.criteria().subList(1, 6).stream()
                .allMatch(criterion -> criterion.missingInformation() != null));
    }

    @Test
    void allPresentCategoriesTotalOneHundredAndAttemptNeedsOutcome() {
        Incident incident = incident("Incident details");
        List<InvestigationEntry> entries = List.of(
                entry(InvestigationEntryType.FINDING, null),
                entry(InvestigationEntryType.HYPOTHESIS, null),
                entry(InvestigationEntryType.ATTEMPT, "Restart restored service"),
                entry(InvestigationEntryType.NEXT_STEP, null)
        );
        Evidence evidence = mock(Evidence.class);

        CompletenessScoreResponse result = scorer.score(
                incident,
                entries,
                List.of(evidence)
        );

        assertEquals(100, result.score());
        assertFalse(result.warning());
        assertEquals(6L, result.criteria().stream()
                .mapToInt(criterion -> criterion.achievedPoints()).count());
    }

    @Test
    void attemptWithoutOutcomeDoesNotEarnItsPoints() {
        CompletenessScoreResponse result = scorer.score(
                incident("Incident details"),
                List.of(entry(InvestigationEntryType.ATTEMPT, "   ")),
                List.of()
        );

        assertEquals(20, result.score());
        assertEquals(0, result.criteria().get(3).achievedPoints());
        assertEquals(20, result.criteria().get(3).maximumPoints());
    }

    private Incident incident(String description) {
        return new Incident(
                new Team("Example team"),
                mock(AppUser.class),
                "Example incident",
                description,
                IncidentSeverity.HIGH
        );
    }

    private InvestigationEntry entry(InvestigationEntryType type, String outcome) {
        InvestigationEntry entry = mock(InvestigationEntry.class);
        when(entry.getType()).thenReturn(type);
        when(entry.getOutcome()).thenReturn(outcome);
        return entry;
    }
}
