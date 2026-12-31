package com.relayproof.incident.service;

import com.relayproof.incident.entity.Incident;
import com.relayproof.incident.entity.IncidentStatus;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

public final class IncidentRules {

    private IncidentRules() {
    }

    /** A closed incident is a finished record. Change its status to work on it again. */
    public static void requireNotClosed(Incident incident) {
        if (incident.getStatus() == IncidentStatus.CLOSED) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "This incident is closed. Reopen it before adding to it."
            );
        }
    }
}
