package com.ridemitra.backend.dto;

import com.ridemitra.backend.entity.DriverProfile;
import com.ridemitra.backend.entity.Ride;
import com.ridemitra.backend.entity.User;
import com.ridemitra.backend.entity.Vehicle;
import com.ridemitra.backend.entity.enums.RideStatus;
import com.ridemitra.backend.entity.enums.VehicleCategory;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Sanitized passenger-facing ride discovery DTO.
 * Exposes only safe public trip, vehicle, and driver summary fields.
 */
public record PassengerRideSearchResponse(
        Long rideId,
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
        int availableLuggageBags,
        BigDecimal farePerPassenger,
        RideStatus status,
        String rideNotes,
        String driverName,
        BigDecimal driverAverageRating,
        int driverCompletedRidesCount,
        String vehicleManufacturer,
        String vehicleModel,
        VehicleCategory vehicleCategory,
        String vehicleRegistrationNumber,
        int allowedRideMitraCapacity
) {
    public static PassengerRideSearchResponse from(Ride ride) {
        DriverProfile driverProfile = ride.getDriverProfile();
        User driverUser = driverProfile.getUser();
        Vehicle vehicle = ride.getVehicle();

        return new PassengerRideSearchResponse(
                ride.getId(),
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
                ride.getAvailableLuggageBags(),
                ride.getFarePerPassenger(),
                ride.getStatus(),
                ride.getRideNotes(),
                driverUser.getFullName(),
                driverProfile.getAverageRating(),
                driverProfile.getCompletedRidesCount(),
                vehicle.getManufacturer(),
                vehicle.getModel(),
                vehicle.getVehicleCategory(),
                vehicle.getRegistrationNumber(),
                vehicle.getAllowedRideMitraCapacity()
        );
    }
}
