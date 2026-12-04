package com.ridemitra.backend.dto;

import com.ridemitra.backend.entity.Booking;
import com.ridemitra.backend.entity.enums.BookingStatus;
import com.ridemitra.backend.entity.enums.RideOptionType;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Sanitized passenger booking summary exposed to the owning ride's driver.
 */
public record DriverBookingSummaryResponse(
        Long bookingId,
        String bookingReference,
        Long rideId,
        String passengerName,
        RideOptionType rideOptionType,
        int requestedSeats,
        int seatsBooked,
        int luggageBagsBooked,
        BigDecimal finalAmount,
        BigDecimal paidAmount,
        BookingStatus status,
        Instant confirmedAt,
        Instant cancelledAt,
        Instant createdAt
) {
    public static DriverBookingSummaryResponse from(Booking booking) {
        return new DriverBookingSummaryResponse(
                booking.getId(),
                booking.getBookingReference(),
                booking.getRide().getId(),
                booking.getPassengerProfile().getUser().getFullName(),
                booking.getRideOptionType(),
                booking.getRequestedSeats(),
                booking.getSeatsBooked(),
                booking.getLuggageBagsBooked(),
                booking.getFinalAmount(),
                booking.getPaidAmount(),
                booking.getStatus(),
                booking.getConfirmedAt(),
                booking.getCancelledAt(),
                booking.getCreatedAt()
        );
    }
}
