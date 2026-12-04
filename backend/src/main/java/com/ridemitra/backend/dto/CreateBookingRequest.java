package com.ridemitra.backend.dto;

import com.ridemitra.backend.entity.enums.RideOptionType;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Request payload for an authenticated passenger to reserve seats on a scheduled ride.
 */
public record CreateBookingRequest(
        @NotNull(message = "Ride ID is required.")
        Long rideId,

        @NotNull(message = "Requested seats count is required.")
        @Min(value = 1, message = "At least 1 seat must be requested.")
        @Max(value = 7, message = "Requested seats must not exceed 7.")
        Integer requestedSeats,

        @NotNull(message = "Luggage bags count is required.")
        @Min(value = 0, message = "Luggage bags cannot be negative.")
        @Max(value = 6, message = "Luggage bags must not exceed 6.")
        Integer luggageBagsBooked,

        @NotNull(message = "Ride option type is required.")
        RideOptionType rideOptionType,

        @NotBlank(message = "Idempotency key is required.")
        @Size(min = 8, max = 64, message = "Idempotency key must be between 8 and 64 characters.")
        String idempotencyKey
) {}
