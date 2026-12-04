package com.ridemitra.backend.entity.enums;

/**
 * Audit action types recorded when administrators review drivers, manage user lifecycle,
 * or verify passenger identity in RideMitra.
 */
public enum AdminActionType {
    DRIVER_APPROVED,
    DRIVER_REJECTED,
    DRIVER_SUSPENDED,
    USER_ACTIVATED,
    USER_DEACTIVATED,
    USER_BLOCKED,
    PASSENGER_IDENTITY_UPDATED,
    BOOKING_CANCELLED,
    REFUND_RETRIED
}
