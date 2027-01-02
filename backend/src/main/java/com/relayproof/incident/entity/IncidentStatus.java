package com.relayproof.incident.entity;

public enum IncidentStatus {
    OPEN,
    INVESTIGATING,
    RESOLVED,
    CLOSED;

    /**
     * Says whether an incident in this status may move to the next one.
     * Keeping the same status is allowed, so other fields can be edited.
     */
    public boolean canMoveTo(IncidentStatus next) {
        if (next == this) {
            return true;
        }
        return switch (this) {
            case OPEN -> next == INVESTIGATING;
            case INVESTIGATING -> next == RESOLVED;
            case RESOLVED -> next == CLOSED || next == INVESTIGATING;
            case CLOSED -> next == INVESTIGATING;
        };
    }
}
