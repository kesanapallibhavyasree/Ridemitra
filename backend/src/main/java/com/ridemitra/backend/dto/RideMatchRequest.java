package com.ridemitra.backend.dto;

import com.ridemitra.backend.entity.enums.RideOptionType;
import com.ridemitra.backend.entity.enums.VehicleCategory;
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
 * Structured request payload for passenger airport ride matching.
 */
public record RideMatchRequest(
        @NotBlank(message = "Source airport code is required.")
        @Pattern(
                regexp = "^[A-Za-z0-9]{3,10}$",
                message = "Source airport code must be 3 to 10 alphanumeric characters."
        )
        String sourceAirportCode,

        @Size(max = 80, message = "Preferred terminal must not exceed 80 characters.")
        String preferredTerminal,

        @Size(max = 80, message = "Preferred pillar must not exceed 80 characters.")
        String preferredPillar,

        @DecimalMin(value = "-90.0", message = "Pickup latitude must be >= -90.0.")
        @DecimalMax(value = "90.0", message = "Pickup latitude must be <= 90.0.")
        Double pickupLatitude,

        @DecimalMin(value = "-180.0", message = "Pickup longitude must be >= -180.0.")
        @DecimalMax(value = "180.0", message = "Pickup longitude must be <= 180.0.")
        Double pickupLongitude,

        @NotBlank(message = "Destination name is required.")
        @Size(min = 2, max = 150, message = "Destination name must be between 2 and 150 characters.")
        String destinationName,

        @Size(max = 120, message = "Destination locality must not exceed 120 characters.")
        String destinationLocality,

        @DecimalMin(value = "-90.0", message = "Destination latitude must be >= -90.0.")
        @DecimalMax(value = "90.0", message = "Destination latitude must be <= 90.0.")
        Double destinationLatitude,

        @DecimalMin(value = "-180.0", message = "Destination longitude must be >= -180.0.")
        @DecimalMax(value = "180.0", message = "Destination longitude must be <= 180.0.")
        Double destinationLongitude,

        @NotNull(message = "Preferred departure time is required.")
        Instant preferredDepartureTime,

        @Min(value = 0, message = "Maximum early minutes cannot be negative.")
        @Max(value = 120, message = "Maximum early minutes must not exceed 120.")
        Integer maxEarlyMinutes,

        @Min(value = 0, message = "Maximum waiting minutes cannot be negative.")
        @Max(value = 240, message = "Maximum waiting minutes must not exceed 240.")
        Integer maxWaitingMinutes,

        @DecimalMin(value = "0.5", message = "Maximum straight-line distance must be at least 0.5 km.")
        @DecimalMax(value = "50.0", message = "Maximum straight-line distance must not exceed 50.0 km.")
        Double maxStraightLineDistanceKm,

        @NotNull(message = "Requested seats is required.")
        @Min(value = 1, message = "Requested seats must be at least 1.")
        @Max(value = 7, message = "Requested seats must not exceed 7.")
        Integer requestedSeats,

        @NotNull(message = "Required luggage bags is required.")
        @Min(value = 0, message = "Required luggage bags cannot be negative.")
        @Max(value = 6, message = "Required luggage bags must not exceed 6.")
        Integer requiredLuggageBags,

        RideOptionType rideOptionType,

        VehicleCategory preferredVehicleCategory,

        Boolean strictVehicleCategory,

        @DecimalMin(value = "1.00", message = "Maximum fare per passenger must be at least 1.00.")
        BigDecimal maxFarePerPassenger,

        Boolean includeAlternatives,

        @Min(value = 1, message = "Result limit must be at least 1.")
        @Max(value = 50, message = "Result limit must not exceed 50.")
        Integer limit
) {}
