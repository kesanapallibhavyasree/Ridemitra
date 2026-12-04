package com.ridemitra.backend.service;

import com.ridemitra.backend.entity.Booking;
import com.ridemitra.backend.entity.Ride;
import com.ridemitra.backend.entity.enums.RefundStatus;
import com.ridemitra.backend.entity.enums.RideOptionType;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;

/**
 * Authoritative backend financial calculator for RideMitra bookings,
 * SOLO10 discounts, 10% advance deposits, and >60-minute 5% cancellation refunds.
 * Never trusts monetary amounts supplied by clients.
 */
@Service
public class BookingPricingService {

    public static final String SOLO_DISCOUNT_CODE = "SOLO10";
    public static final BigDecimal SOLO_DISCOUNT_PERCENT = new BigDecimal("10.00");
    public static final BigDecimal SOLO_DISCOUNT_RATIO = new BigDecimal("0.10");
    public static final BigDecimal ADVANCE_RATIO = new BigDecimal("0.10");
    public static final BigDecimal CANCELLATION_REFUND_PERCENT = new BigDecimal("5.00");
    public static final BigDecimal CANCELLATION_REFUND_RATIO = new BigDecimal("0.05");
    public static final Duration REFUND_CUTOFF_BEFORE_DEPARTURE = Duration.ofMinutes(60);

    public BookingPricingBreakdown calculateBookingPricing(
            Ride ride,
            RideOptionType rideOptionType,
            int requestedSeats
    ) {
        BigDecimal unitFare = ride.getFarePerPassenger().setScale(2, RoundingMode.HALF_UP);
        int seatsToReserve;
        BigDecimal originalAmount;
        String discountCode;
        BigDecimal discountPercent;
        BigDecimal discountAmount;

        if (rideOptionType == RideOptionType.SOLO_RIDE) {
            seatsToReserve = ride.getTotalOfferedSeats();
            originalAmount = unitFare.multiply(BigDecimal.valueOf(seatsToReserve)).setScale(2, RoundingMode.HALF_UP);
            discountCode = SOLO_DISCOUNT_CODE;
            discountPercent = SOLO_DISCOUNT_PERCENT;
            discountAmount = originalAmount.multiply(SOLO_DISCOUNT_RATIO).setScale(2, RoundingMode.HALF_UP);
        } else {
            seatsToReserve = requestedSeats;
            originalAmount = unitFare.multiply(BigDecimal.valueOf(seatsToReserve)).setScale(2, RoundingMode.HALF_UP);
            discountCode = null;
            discountPercent = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
            discountAmount = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }

        BigDecimal finalAmount = originalAmount.subtract(discountAmount).setScale(2, RoundingMode.HALF_UP);
        BigDecimal advanceAmount = finalAmount.multiply(ADVANCE_RATIO).setScale(2, RoundingMode.HALF_UP);
        BigDecimal remainingAmount = finalAmount.subtract(advanceAmount).setScale(2, RoundingMode.HALF_UP);

        return new BookingPricingBreakdown(
                seatsToReserve,
                unitFare,
                originalAmount,
                discountCode,
                discountPercent,
                discountAmount,
                finalAmount,
                advanceAmount,
                remainingAmount
        );
    }

    /**
     * Evaluates cancellation refund eligibility:
     * - Strictly > 60 minutes before departure: 5% of booking finalAmount, capped at paidAmount.
     * - Within or exactly 60 minutes before departure (or paidAmount == 0): zero refund.
     */
    public RefundCalculation calculateCancellationRefund(Booking booking, Instant cancelledAt) {
        Instant effectiveCancelTime = cancelledAt != null ? cancelledAt : Instant.now();
        Instant departureTime = booking.getRide().getDepartureTime();
        Duration timeBeforeDeparture = Duration.between(effectiveCancelTime, departureTime);

        boolean eligibleWindow = timeBeforeDeparture.compareTo(REFUND_CUTOFF_BEFORE_DEPARTURE) > 0;
        BigDecimal paidAmount = booking.getPaidAmount() != null ? booking.getPaidAmount() : BigDecimal.ZERO;

        if (!eligibleWindow || paidAmount.compareTo(BigDecimal.ZERO) <= 0) {
            return new RefundCalculation(
                    BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                    BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                    RefundStatus.NOT_APPLICABLE
            );
        }

        BigDecimal fivePercentOfFinal = booking.getFinalAmount()
                .multiply(CANCELLATION_REFUND_RATIO)
                .setScale(2, RoundingMode.HALF_UP);
        BigDecimal cappedRefund = fivePercentOfFinal.min(paidAmount).setScale(2, RoundingMode.HALF_UP);

        if (cappedRefund.compareTo(BigDecimal.ZERO) <= 0) {
            return new RefundCalculation(
                    BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                    BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                    RefundStatus.NOT_APPLICABLE
            );
        }

        return new RefundCalculation(
                cappedRefund,
                CANCELLATION_REFUND_PERCENT,
                RefundStatus.INITIATED
        );
    }

    public record BookingPricingBreakdown(
            int seatsToReserve,
            BigDecimal unitFare,
            BigDecimal originalAmount,
            String discountCode,
            BigDecimal discountPercent,
            BigDecimal discountAmount,
            BigDecimal finalAmount,
            BigDecimal advanceAmount,
            BigDecimal remainingAmount
    ) {}

    public record RefundCalculation(
            BigDecimal refundAmount,
            BigDecimal refundPercentage,
            RefundStatus initialStatus
    ) {}
}
