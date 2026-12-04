package com.ridemitra.backend.entity.enums;

/**
 * Lifecycle status of a scheduled airport carpool ride in RideMitra.
 * SCHEDULED and FULL are automatically synchronized with availableSeats.
 * COMPLETED, CANCELLED, and EXPIRED are terminal states.
 */
public enum RideStatus {
    SCHEDULED,
    FULL,
    IN_PROGRESS,
    COMPLETED,
    CANCELLED,
    EXPIRED;

    public boolean isTerminal() {
        return this == COMPLETED || this == CANCELLED || this == EXPIRED;
    }

    public boolean isEditable() {
        return this == SCHEDULED || this == FULL;
    }
}
