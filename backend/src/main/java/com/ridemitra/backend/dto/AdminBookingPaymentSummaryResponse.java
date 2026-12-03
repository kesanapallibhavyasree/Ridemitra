package com.ridemitra.backend.dto;

/**
 * Honest summary response for Bookings and Payments modules prior to Phase 5.9+ entity implementation.
 */
public record AdminBookingPaymentSummaryResponse(
        String module,
        boolean supportedInCurrentPhase,
        String plannedPhase,
        String statusMessage,
        long totalPassengers,
        long totalApprovedDrivers,
        long totalOnlineDrivers,
        long totalCompletedPassengerRides,
        long totalCompletedDriverRides,
        String configuredPolicyNotes
) {}
