package com.ridemitra.backend.dto;

import com.ridemitra.backend.entity.RideRequest;
import com.ridemitra.backend.entity.enums.RideOptionType;
import com.ridemitra.backend.entity.enums.RideRequestStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * Driver-facing representation of an eligible open {@link RideRequest} ranked for allocation.
 * Passenger phone/email are never disclosed before driver acceptance creates a CONFIRMED booking.
 */
public record DriverAvailableRequestResponse(
        Long rideRequestId,
        String requestReference,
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
        BigDecimal estimatedTotalFare,
        BigDecimal advanceAmount,
        BigDecimal remainingAmount,
        BigDecimal driverEstimatedPayout,
        RideRequestStatus status,
        boolean advancePaid,
        Instant allocationExpiresAt,
        double matchScore,
        String matchQualityLabel,
        List<String> matchReasons,
        Instant createdAt
) {
    public static DriverAvailableRequestResponse from(
            RideRequest req,
            double matchScore,
            String matchQualityLabel,
            List<String> matchReasons
    ) {
        return new DriverAvailableRequestResponse(
                req.getId(),
                req.getRequestReference(),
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
                req.getFinalAmount(),
                req.getAdvanceAmount(),
                req.getRemainingAmount(),
                req.getOriginalAmount(), // Driver payout excludes platform SOLO10 subsidy
                req.getStatus(),
                req.isAdvancePaid(),
                req.getAllocationExpiresAt(),
                matchScore,
                matchQualityLabel,
                matchReasons != null ? matchReasons : List.of(),
                req.getCreatedAt()
        );
    }
}
