package com.ridemitra.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Request payload for cancelling a ride with a clear driver-provided reason.
 */
public record CancelRideRequest(
        @NotBlank(message = "Cancellation reason is required.")
        @Size(min = 10, max = 255, message = "Cancellation reason must be between 10 and 255 characters.")
        String reason
) {}
