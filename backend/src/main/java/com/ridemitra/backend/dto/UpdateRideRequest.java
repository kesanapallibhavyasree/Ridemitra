package com.ridemitra.backend.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Partial update payload for permitted fields on a SCHEDULED or FULL ride.
 */
public record UpdateRideRequest(
        @Size(min = 2, max = 80, message = "Pickup terminal must be between 2 and 80 characters.")
        String pickupTerminal,

        @Size(max = 80, message = "Pickup pillar must not exceed 80 characters.")
        String pickupPillar,

        @Size(min = 2, max = 150, message = "Destination name must be between 2 and 150 characters.")
        String destinationName,

        @Size(min = 2, max = 120, message = "Destination locality must be between 2 and 120 characters.")
        String destinationLocality,

        @DecimalMin(value = "-90.0", message = "Destination latitude must be >= -90.0.")
        @DecimalMax(value = "90.0", message = "Destination latitude must be <= 90.0.")
        Double destinationLatitude,

        @DecimalMin(value = "-180.0", message = "Destination longitude must be >= -180.0.")
        @DecimalMax(value = "180.0", message = "Destination longitude must be <= 180.0.")
        Double destinationLongitude,

        @DecimalMin(value = "0.10", message = "Estimated distance must be positive.")
        BigDecimal estimatedDistanceKm,

        @Min(value = 1, message = "Estimated duration must be at least 1 minute.")
        @Max(value = 1440, message = "Estimated duration must not exceed 1440 minutes.")
        Integer estimatedDurationMinutes,

        Instant departureTime,

        @Min(value = 1, message = "Total offered seats must be at least 1.")
        @Max(value = 7, message = "Total offered seats must not exceed 7.")
        Integer totalOfferedSeats,

        @Min(value = 0, message = "Available luggage bags cannot be negative.")
        @Max(value = 6, message = "Available luggage bags must not exceed 6.")
        Integer availableLuggageBags,

        @DecimalMin(value = "1.00", message = "Fare per passenger must be at least 1.00.")
        BigDecimal farePerPassenger,

        @Size(max = 500, message = "Ride notes must not exceed 500 characters.")
        String rideNotes
) {}
