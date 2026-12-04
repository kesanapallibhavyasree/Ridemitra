package com.ridemitra.backend.entity.enums;

/**
 * Lifecycle states of a passenger airport ride booking.
 */
public enum BookingStatus {
    PENDING_PAYMENT,
    CONFIRMED,
    CANCELLED,
    EXPIRED,
    COMPLETED;

    public boolean isTerminal() {
        return this == CANCELLED || this == EXPIRED || this == COMPLETED;
    }

    public boolean holdsSeats() {
        return this == PENDING_PAYMENT || this == CONFIRMED;
    }
}
