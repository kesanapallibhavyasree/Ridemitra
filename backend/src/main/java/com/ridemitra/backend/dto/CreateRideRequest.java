package com.ridemitra.backend.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Request payload for an approved, eligible driver to publish a new airport carpool ride.
 */
public record CreateRideRequest(
        @NotBlank(message = "Source airport code is required.")
        @Pattern(
                regexp = "^[A-Za-z0-9]{3,10}$",
                message = "Source airport code must be 3 to 10 alphanumeric characters."
        )
        String sourceAirportCode,

        @Size(max = 120, message = "Source airport name must not exceed 120 characters.")
        String sourceAirportName,

        @NotBlank(message = "Pickup terminal is required.")
        @Size(min = 2, max = 80, message = "Pickup terminal must be between 2 and 80 characters.")
        String pickupTerminal,

        @Size(max = 80, message = "Pickup pillar must not exceed 80 characters.")
        String pickupPillar,

        @NotBlank(message = "Destination name is required.")
        @Size(min = 2, max = 150, message = "Destination name must be between 2 and 150 characters.")
        String destinationName,

        @NotBlank(message = "Destination locality is required.")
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

        @NotNull(message = "Departure time is required.")
        Instant departureTime,

        @NotNull(message = "Total offered seats is required.")
        @Min(value = 1, message = "Total offered seats must be at least 1.")
        @Max(value = 7, message = "Total offered seats must not exceed 7.")
        Integer totalOfferedSeats,

        @NotNull(message = "Available luggage bags is required.")
        @Min(value = 0, message = "Available luggage bags cannot be negative.")
        @Max(value = 6, message = "Available luggage bags must not exceed 6.")
        Integer availableLuggageBags,

        @NotNull(message = "Fare per passenger is required.")
        @DecimalMin(value = "1.00", message = "Fare per passenger must be at least 1.00.")
        BigDecimal farePerPassenger,

        @Size(max = 500, message = "Ride notes must not exceed 500 characters.")
        String rideNotes
) {}
