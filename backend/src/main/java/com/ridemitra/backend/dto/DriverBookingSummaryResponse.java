package com.ridemitra.backend.dto;

import com.ridemitra.backend.entity.Booking;
import com.ridemitra.backend.entity.Ride;
import com.ridemitra.backend.entity.enums.BookingStatus;
import com.ridemitra.backend.entity.enums.RideOptionType;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Sanitized passenger booking summary exposed to the owning ride's driver.
 * Passenger phone is shared only once a booking is CONFIRMED.
 */
public record DriverBookingSummaryResponse(
        Long bookingId,
        String bookingReference,
        Long rideId,
        String sourceAirportCode,
        String pickupTerminal,
        String pickupPillar,
        String destinationName,
        String destinationLocality,
        Instant departureTime,
        String passengerName,
        String passengerPhone,
        RideOptionType rideOptionType,
        int requestedSeats,
        int seatsBooked,
        int luggageBagsBooked,
        BigDecimal finalAmount,
        BigDecimal advanceAmount,
        BigDecimal paidAmount,
        BigDecimal remainingAmount,
        BookingStatus status,
        Instant paymentExpiresAt,
        Instant confirmedAt,
        Instant cancelledAt,
        String cancellationReason,
        Instant createdAt
) {
    public static DriverBookingSummaryResponse from(Booking booking) {
        Ride ride = booking.getRide();
        String contactPhone = booking.getStatus() == BookingStatus.CONFIRMED
                ? booking.getPassengerProfile().getUser().getPhoneNumber()
                : null;
        return new DriverBookingSummaryResponse(
                booking.getId(),
                booking.getBookingReference(),
                ride.getId(),
                ride.getSourceAirportCode(),
                ride.getPickupTerminal(),
                ride.getPickupPillar(),
                ride.getDestinationName(),
                ride.getDestinationLocality(),
                ride.getDepartureTime(),
                booking.getPassengerProfile().getUser().getFullName(),
                contactPhone,
                booking.getRideOptionType(),
                booking.getRequestedSeats(),
                booking.getSeatsBooked(),
                booking.getLuggageBagsBooked(),
                booking.getFinalAmount(),
                booking.getAdvanceAmount(),
                booking.getPaidAmount(),
                booking.getEffectiveRemainingAmount(),
                booking.getStatus(),
                booking.getPaymentExpiresAt(),
                booking.getConfirmedAt(),
                booking.getCancelledAt(),
                booking.getCancellationReason(),
                booking.getCreatedAt()
        );
    }
}
