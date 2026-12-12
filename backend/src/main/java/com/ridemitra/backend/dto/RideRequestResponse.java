package com.ridemitra.backend.dto;

import com.ridemitra.backend.entity.DriverProfile;
import com.ridemitra.backend.entity.RideRequest;
import com.ridemitra.backend.entity.Vehicle;
import com.ridemitra.backend.entity.enums.RideOptionType;
import com.ridemitra.backend.entity.enums.RideRequestStatus;
import com.ridemitra.backend.entity.enums.VehicleCategory;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Sanitized passenger-facing representation of a Path 2 on-demand {@link RideRequest}.
 * Strictly withholds driver/vehicle/booking confirmation details until a driver actually accepts (ASSIGNED).
 */
public record RideRequestResponse(
        Long rideRequestId,
        String requestReference,
        Long passengerProfileId,
        String passengerName,
        String sourceAirportCode,
        String sourceAirportName,
        String pickupTerminal,
        String pickupPillar,
        String destinationName,
        String destinationLocality,
        BigDecimal estimatedDistanceKm,
        Integer estimatedDurationMinutes,
        Instant departureTime,
        RideOptionType rideOptionType,
        int requestedSeats,
        int sharingPassengerCount,
        int requiredLuggageBags,
        BigDecimal unitFare,
        BigDecimal originalAmount,
        String discountCode,
        BigDecimal discountPercent,
        BigDecimal discountAmount,
        BigDecimal finalAmount,
        BigDecimal advanceAmount,
        BigDecimal remainingAmount,
        BigDecimal paidAmount,
        boolean advancePaid,
        RideRequestStatus status,
        Instant paymentExpiresAt,
        Instant allocationExpiresAt,
        Instant advancePaidAt,
        String assignedDriverName,
        BigDecimal assignedDriverRating,
        String assignedDriverPhone,
        String assignedVehicleModel,
        String assignedVehicleRegistration,
        VehicleCategory assignedVehicleCategory,
        Long assignedRideId,
        Long convertedBookingId,
        String convertedBookingReference,
        Instant assignedAt,
        Instant cancelledAt,
        String cancellationReason,
        Instant createdAt,
        Instant updatedAt
) {
    public static RideRequestResponse from(RideRequest req) {
        boolean assigned = req.getStatus() == RideRequestStatus.ASSIGNED
                && req.getAssignedDriverProfile() != null
                && req.getAssignedVehicle() != null;
        DriverProfile dp = assigned ? req.getAssignedDriverProfile() : null;
        Vehicle veh = assigned ? req.getAssignedVehicle() : null;

        return new RideRequestResponse(
                req.getId(),
                req.getRequestReference(),
                req.getPassengerProfile().getId(),
                req.getPassengerProfile().getUser().getFullName(),
                req.getSourceAirportCode(),
                req.getSourceAirportName(),
                req.getPickupTerminal(),
                req.getPickupPillar(),
                req.getDestinationName(),
                req.getDestinationLocality(),
                req.getEstimatedDistanceKm(),
                req.getEstimatedDurationMinutes(),
                req.getDepartureTime(),
                req.getRideOptionType(),
                req.getRequestedSeats(),
                req.getSharingPassengerCount(),
                req.getRequiredLuggageBags(),
                req.getUnitFare(),
                req.getOriginalAmount(),
                req.getDiscountCode(),
                req.getDiscountPercent(),
                req.getDiscountAmount(),
                req.getFinalAmount(),
                req.getAdvanceAmount(),
                req.getRemainingAmount(),
                req.getPaidAmount(),
                req.isAdvancePaid(),
                req.getStatus(),
                req.getPaymentExpiresAt(),
                req.getAllocationExpiresAt(),
                req.getAdvancePaidAt(),
                assigned ? dp.getUser().getFullName() : null,
                assigned ? dp.getAverageRating() : null,
                assigned ? dp.getUser().getPhoneNumber() : null,
                assigned ? (veh.getManufacturer() + " " + veh.getModel()).trim() : null,
                assigned ? veh.getRegistrationNumber() : null,
                assigned ? veh.getVehicleCategory() : null,
                assigned && req.getAssignedRide() != null ? req.getAssignedRide().getId() : null,
                assigned && req.getConvertedBooking() != null ? req.getConvertedBooking().getId() : null,
                assigned && req.getConvertedBooking() != null ? req.getConvertedBooking().getBookingReference() : null,
                req.getAssignedAt(),
                req.getCancelledAt(),
                req.getCancellationReason(),
                req.getCreatedAt(),
                req.getUpdatedAt()
        );
    }
}
