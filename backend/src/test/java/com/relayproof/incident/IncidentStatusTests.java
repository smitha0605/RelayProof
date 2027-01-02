package com.relayproof.incident;

import com.relayproof.incident.entity.IncidentStatus;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

import static com.relayproof.incident.entity.IncidentStatus.CLOSED;
import static com.relayproof.incident.entity.IncidentStatus.INVESTIGATING;
import static com.relayproof.incident.entity.IncidentStatus.OPEN;
import static com.relayproof.incident.entity.IncidentStatus.RESOLVED;
import static org.junit.jupiter.api.Assertions.assertEquals;

class IncidentStatusTests {

    private static final Map<IncidentStatus, Set<IncidentStatus>> ALLOWED = Map.of(
            OPEN, EnumSet.of(OPEN, INVESTIGATING),
            INVESTIGATING, EnumSet.of(INVESTIGATING, RESOLVED),
            RESOLVED, EnumSet.of(RESOLVED, CLOSED, INVESTIGATING),
            CLOSED, EnumSet.of(CLOSED, INVESTIGATING)
    );

    @Test
    void allowsOnlyTheListedStatusChanges() {
        for (IncidentStatus from : IncidentStatus.values()) {
            for (IncidentStatus to : IncidentStatus.values()) {
                assertEquals(ALLOWED.get(from).contains(to), from.canMoveTo(to),
                        from + " -> " + to);
            }
        }
    }
}
