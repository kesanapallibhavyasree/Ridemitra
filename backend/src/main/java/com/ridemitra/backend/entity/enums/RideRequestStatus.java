package com.ridemitra.backend.entity.enums;

/**
 * Lifecycle states of an on-demand passenger airport {@code RideRequest}
 * when no pre-scheduled matching driver ride was available.
 */
public enum RideRequestStatus {
    DRIVER_ALLOCATION_PENDING,
    ASSIGNED,
    CANCELLED,
    EXPIRED_NO_DRIVER,
    EXPIRED_UNPAID;

    public boolean isTerminal() {
        return this == ASSIGNED
                || this == CANCELLED
                || this == EXPIRED_NO_DRIVER
                || this == EXPIRED_UNPAID;
    }

    public boolean isAwaitingDriver() {
        return this == DRIVER_ALLOCATION_PENDING;
    }
}
