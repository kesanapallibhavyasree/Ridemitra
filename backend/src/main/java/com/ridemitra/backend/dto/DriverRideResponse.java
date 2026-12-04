package com.ridemitra.backend.dto;

import com.ridemitra.backend.entity.Ride;
import com.ridemitra.backend.entity.Vehicle;
import com.ridemitra.backend.entity.enums.RideStatus;
import com.ridemitra.backend.entity.enums.VehicleCategory;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Detailed ride response DTO for the owning authenticated driver.
 */
public record DriverRideResponse(
        Long rideId,
        Long driverProfileId,
        Long vehicleId,
        String vehicleRegistrationNumber,
        String vehicleManufacturer,
        String vehicleModel,
        VehicleCategory vehicleCategory,
        int vehicleAllowedRideMitraCapacity,
        int vehicleMaxLuggageCapacityBags,
        String sourceAirportCode,
        String sourceAirportName,
        String pickupTerminal,
        String pickupPillar,
        String destinationName,
        String destinationLocality,
        Double destinationLatitude,
        Double destinationLongitude,
        BigDecimal estimatedDistanceKm,
        Integer estimatedDurationMinutes,
        Instant departureTime,
        int totalOfferedSeats,
        int availableSeats,
        int reservedSeats,
        int availableLuggageBags,
        BigDecimal farePerPassenger,
        RideStatus status,
        String rideNotes,
        String cancellationReason,
        Instant startedAt,
        Instant completedAt,
        Instant cancelledAt,
        Instant createdAt,
        Instant updatedAt
) {
    public static DriverRideResponse from(Ride ride) {
        Vehicle vehicle = ride.getVehicle();
        return new DriverRideResponse(
                ride.getId(),
                ride.getDriverProfile().getId(),
                vehicle.getId(),
                vehicle.getRegistrationNumber(),
                vehicle.getManufacturer(),
                vehicle.getModel(),
                vehicle.getVehicleCategory(),
                vehicle.getAllowedRideMitraCapacity(),
                vehicle.getLuggageCapacityBags(),
                ride.getSourceAirportCode(),
                ride.getSourceAirportName(),
                ride.getPickupTerminal(),
                ride.getPickupPillar(),
                ride.getDestinationName(),
                ride.getDestinationLocality(),
                ride.getDestinationLatitude(),
                ride.getDestinationLongitude(),
                ride.getEstimatedDistanceKm(),
                ride.getEstimatedDurationMinutes(),
                ride.getDepartureTime(),
                ride.getTotalOfferedSeats(),
                ride.getAvailableSeats(),
                ride.getReservedSeatsCount(),
                ride.getAvailableLuggageBags(),
                ride.getFarePerPassenger(),
                ride.getStatus(),
                ride.getRideNotes(),
                ride.getCancellationReason(),
                ride.getStartedAt(),
                ride.getCompletedAt(),
                ride.getCancelledAt(),
                ride.getCreatedAt(),
                ride.getUpdatedAt()
        );
    }
}
