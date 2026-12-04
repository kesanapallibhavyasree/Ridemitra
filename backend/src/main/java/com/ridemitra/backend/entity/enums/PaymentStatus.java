package com.ridemitra.backend.entity.enums;

/**
 * Lifecycle states of a booking payment transaction.
 */
public enum PaymentStatus {
    INITIATED,
    AUTHORIZED,
    CAPTURED,
    FAILED,
    REFUNDED,
    PARTIALLY_REFUNDED
}
