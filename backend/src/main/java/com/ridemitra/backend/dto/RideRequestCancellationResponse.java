package com.ridemitra.backend.dto;

/**
 * Response returned when a passenger cancels an unallocated {@code RideRequest}.
 */
public record RideRequestCancellationResponse(
        RideRequestResponse rideRequest,
        RefundResponse refund,
        String message
) {}
