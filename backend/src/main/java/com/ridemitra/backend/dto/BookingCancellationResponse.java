package com.ridemitra.backend.dto;

/**
 * Combined response returned upon booking cancellation.
 */
public record BookingCancellationResponse(
        BookingResponse booking,
        RefundResponse refund,
        String message
) {}
