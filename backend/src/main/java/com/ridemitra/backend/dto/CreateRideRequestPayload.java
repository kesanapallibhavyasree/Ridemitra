package com.ridemitra.backend.dto;

import com.ridemitra.backend.entity.enums.RideOptionType;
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
 * Passenger request payload for Path 2 on-demand airport ride allocation when
 * no scheduled matching driver ride is currently available.
 */
public record CreateRideRequestPayload(
        @NotBlank(message = "Source airport code is required.")
        @Pattern(regexp = "^[A-Za-z0-9]{3,10}$", message = "Source airport code must be 3 to 10 alphanumeric characters.")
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

        @DecimalMin(value = "-90.0") @DecimalMax(value = "90.0")
        Double destinationLatitude,

        @DecimalMin(value = "-180.0") @DecimalMax(value = "180.0")
        Double destinationLongitude,

        @DecimalMin(value = "0.10") @DecimalMax(value = "500.0")
        BigDecimal estimatedDistanceKm,

        @Min(1) @Max(1440)
        Integer estimatedDurationMinutes,

        @NotNull(message = "Departure time is required.")
        Instant departureTime,

        @NotNull(message = "Ride option type is required.")
        RideOptionType rideOptionType,

        @NotNull(message = "Requested seats count is required.")
        @Min(value = 1, message = "At least 1 seat must be requested.")
        @Max(value = 7, message = "Requested seats must not exceed 7.")
        Integer requestedSeats,

        @Min(value = 1, message = "Sharing passenger count must be between 1 and 3.")
        @Max(value = 3, message = "Sharing passenger count must not exceed 3.")
        Integer sharingPassengerCount,

        @NotNull(message = "Luggage bags count is required.")
        @Min(value = 0, message = "Luggage bags cannot be negative.")
        @Max(value = 6, message = "Luggage bags must not exceed 6.")
        Integer requiredLuggageBags,

        @NotBlank(message = "Idempotency key is required.")
        @Size(min = 8, max = 64, message = "Idempotency key must be between 8 and 64 characters.")
        String idempotencyKey,

        @Size(max = 500, message = "Notes must not exceed 500 characters.")
        String notes
) {}
