package com.ridemitra.backend.dto;

import com.ridemitra.backend.entity.Booking;
import com.ridemitra.backend.entity.Ride;
import com.ridemitra.backend.entity.enums.BookingStatus;
import com.ridemitra.backend.entity.enums.RideOptionType;
import com.ridemitra.backend.entity.enums.VehicleCategory;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Sanitized booking details returned to authenticated passengers and administrators.
 */
public record BookingResponse(
        Long bookingId,
        String bookingReference,
        Long rideId,
        Long passengerProfileId,
        String passengerName,
        RideOptionType rideOptionType,
        int requestedSeats,
        int seatsBooked,
        int luggageBagsBooked,
        BigDecimal unitFare,
        BigDecimal originalAmount,
        String discountCode,
        BigDecimal discountPercent,
        BigDecimal discountAmount,
        BigDecimal finalAmount,
        BigDecimal advanceAmount,
        BigDecimal remainingAmount,
        BigDecimal paidAmount,
        BookingStatus status,
        Instant paymentExpiresAt,
        Instant confirmedAt,
        Instant cancelledAt,
        String cancellationReason,
        String sourceAirportCode,
        String pickupTerminal,
        String pickupPillar,
        String destinationName,
        String destinationLocality,
        Instant departureTime,
        String driverName,
        String vehicleRegistrationNumber,
        VehicleCategory vehicleCategory,
        Instant createdAt,
        Instant updatedAt
) {
    public static BookingResponse from(Booking booking) {
        Ride ride = booking.getRide();
        return new BookingResponse(
                booking.getId(),
                booking.getBookingReference(),
                ride.getId(),
                booking.getPassengerProfile().getId(),
                booking.getPassengerProfile().getUser().getFullName(),
                booking.getRideOptionType(),
                booking.getRequestedSeats(),
                booking.getSeatsBooked(),
                booking.getLuggageBagsBooked(),
                booking.getUnitFare(),
                booking.getOriginalAmount(),
                booking.getDiscountCode(),
                booking.getDiscountPercent(),
                booking.getDiscountAmount(),
                booking.getFinalAmount(),
                booking.getAdvanceAmount(),
                booking.getEffectiveRemainingAmount(),
                booking.getPaidAmount(),
                booking.getStatus(),
                booking.getPaymentExpiresAt(),
                booking.getConfirmedAt(),
                booking.getCancelledAt(),
                booking.getCancellationReason(),
                ride.getSourceAirportCode(),
                ride.getPickupTerminal(),
                ride.getPickupPillar(),
                ride.getDestinationName(),
                ride.getDestinationLocality(),
                ride.getDepartureTime(),
                ride.getDriverProfile().getUser().getFullName(),
                ride.getVehicle().getRegistrationNumber(),
                ride.getVehicle().getVehicleCategory(),
                booking.getCreatedAt(),
                booking.getUpdatedAt()
        );
    }
}
