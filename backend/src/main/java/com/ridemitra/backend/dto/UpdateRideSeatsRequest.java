package com.ridemitra.backend.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * Request payload to safely reconfigure total offered passenger seats on a ride
 * without breaking reserved seat counts or N-1 vehicle capacity.
 */
public record UpdateRideSeatsRequest(
        @NotNull(message = "Total offered seats is required.")
        @Min(value = 1, message = "Total offered seats must be at least 1.")
        @Max(value = 7, message = "Total offered seats must not exceed 7.")
        Integer totalOfferedSeats
) {}
