package com.ridemitra.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Payload to initiate a 10% advance deposit order for an on-demand {@code RideRequest}.
 */
public record InitiateRideRequestPaymentPayload(
        @NotBlank(message = "Idempotency key is required.")
        @Size(min = 8, max = 64, message = "Idempotency key must be between 8 and 64 characters.")
        String idempotencyKey
) {}
