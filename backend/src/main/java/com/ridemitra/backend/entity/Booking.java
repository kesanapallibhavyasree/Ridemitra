package com.ridemitra.backend.entity;

import com.ridemitra.backend.entity.enums.BookingStatus;
import com.ridemitra.backend.entity.enums.RideOptionType;
import com.ridemitra.backend.exception.InvalidRequestException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Passenger seat reservation on a scheduled RideMitra airport {@link Ride}.
 * Stores immutable backend-calculated fare, SOLO10 discount, 10% advance,
 * payment expiry deadline, and cancellation metadata.
 */
@Entity
@Table(
        name = "bookings",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_bookings_reference", columnNames = "booking_reference"),
                @UniqueConstraint(name = "uk_bookings_idempotency_key", columnNames = "idempotency_key")
        },
        indexes = {
                @Index(name = "idx_bookings_passenger_status", columnList = "passenger_profile_id, status"),
                @Index(name = "idx_bookings_ride_status", columnList = "ride_id, status"),
                @Index(name = "idx_bookings_expiry", columnList = "status, payment_expires_at")
        }
)
public class Booking extends BaseEntity {

    @Version
    @Column(name = "version", nullable = false)
    private Long version = 0L;

    @NotBlank
    @Size(max = 32)
    @Column(name = "booking_reference", nullable = false, length = 32)
    private String bookingReference;

    @NotBlank
    @Size(max = 64)
    @Column(name = "idempotency_key", nullable = false, length = 64)
    private String idempotencyKey;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "ride_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_booking_ride")
    )
    private Ride ride;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "passenger_profile_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_booking_passenger_profile")
    )
    private PassengerProfile passengerProfile;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "ride_option_type", nullable = false, length = 20)
    private RideOptionType rideOptionType;

    @Min(1)
    @Column(name = "requested_seats", nullable = false)
    private int requestedSeats;

    @Min(1)
    @Column(name = "seats_booked", nullable = false)
    private int seatsBooked;

    @Min(0)
    @Column(name = "luggage_bags_booked", nullable = false)
    private int luggageBagsBooked;

    @NotNull
    @DecimalMin("0.00")
    @Column(name = "unit_fare", nullable = false, precision = 10, scale = 2)
    private BigDecimal unitFare;

    @NotNull
    @DecimalMin("0.00")
    @Column(name = "original_amount", nullable = false, precision = 10, scale = 2)
    private BigDecimal originalAmount;

    @Size(max = 30)
    @Column(name = "discount_code", length = 30)
    private String discountCode;

    @NotNull
    @DecimalMin("0.00")
    @Column(name = "discount_percent", nullable = false, precision = 5, scale = 2)
    private BigDecimal discountPercent = BigDecimal.ZERO;

    @NotNull
    @DecimalMin("0.00")
    @Column(name = "discount_amount", nullable = false, precision = 10, scale = 2)
    private BigDecimal discountAmount = BigDecimal.ZERO;

    @NotNull
    @DecimalMin("0.00")
    @Column(name = "final_amount", nullable = false, precision = 10, scale = 2)
    private BigDecimal finalAmount;

    @NotNull
    @DecimalMin("0.00")
    @Column(name = "advance_amount", nullable = false, precision = 10, scale = 2)
    private BigDecimal advanceAmount;

    @NotNull
    @DecimalMin("0.00")
    @Column(name = "remaining_amount", nullable = false, precision = 10, scale = 2)
    private BigDecimal remainingAmount;

    @NotNull
    @DecimalMin("0.00")
    @Column(name = "paid_amount", nullable = false, precision = 10, scale = 2)
    private BigDecimal paidAmount = BigDecimal.ZERO;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private BookingStatus status = BookingStatus.PENDING_PAYMENT;

    @NotNull
    @Column(name = "payment_expires_at", nullable = false)
    private Instant paymentExpiresAt;

    @Column(name = "confirmed_at")
    private Instant confirmedAt;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @Size(max = 255)
    @Column(name = "cancellation_reason", length = 255)
    private String cancellationReason;

    @Column(name = "cancelled_by_user_id")
    private Long cancelledByUserId;

    protected Booking() {
        // Required by JPA
    }

    public Booking(
            String bookingReference,
            String idempotencyKey,
            Ride ride,
            PassengerProfile passengerProfile,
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
            Instant paymentExpiresAt
    ) {
        this.bookingReference = bookingReference;
        this.idempotencyKey = idempotencyKey;
        this.ride = ride;
        this.passengerProfile = passengerProfile;
        this.rideOptionType = rideOptionType;
        this.requestedSeats = requestedSeats;
        this.seatsBooked = seatsBooked;
        this.luggageBagsBooked = luggageBagsBooked;
        this.unitFare = unitFare;
        this.originalAmount = originalAmount;
        this.discountCode = discountCode;
        this.discountPercent = discountPercent != null ? discountPercent : BigDecimal.ZERO;
        this.discountAmount = discountAmount != null ? discountAmount : BigDecimal.ZERO;
        this.finalAmount = finalAmount;
        this.advanceAmount = advanceAmount;
        this.remainingAmount = remainingAmount;
        this.paidAmount = BigDecimal.ZERO;
        this.status = BookingStatus.PENDING_PAYMENT;
        this.paymentExpiresAt = paymentExpiresAt;
    }

    public boolean isPaymentExpired(Instant referenceTime) {
        Instant effective = referenceTime != null ? referenceTime : Instant.now();
        return status == BookingStatus.PENDING_PAYMENT && effective.isAfter(paymentExpiresAt);
    }

    public void confirm(Instant confirmedAt) {
        if (status == BookingStatus.CONFIRMED) {
            return;
        }
        if (status != BookingStatus.PENDING_PAYMENT) {
            throw new InvalidRequestException("Only PENDING_PAYMENT bookings can be confirmed (current: " + status + ").");
        }
        this.status = BookingStatus.CONFIRMED;
        this.confirmedAt = confirmedAt != null ? confirmedAt : Instant.now();
    }

    public void recordPaidAmount(BigDecimal capturedAmount) {
        if (capturedAmount == null || capturedAmount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidRequestException("Captured payment amount must be positive.");
        }
        BigDecimal updatedPaid = this.paidAmount.add(capturedAmount);
        if (updatedPaid.compareTo(this.finalAmount) > 0) {
            throw new InvalidRequestException("Captured payment total cannot exceed the final booking fare.");
        }
        this.paidAmount = updatedPaid;
        this.remainingAmount = this.finalAmount.subtract(this.paidAmount).max(BigDecimal.ZERO);
    }

    /**
     * Returns authoritative remaining balance:
     * - Once any payment is captured (paidAmount > 0): finalAmount - paidAmount (never negative).
     * - Prior to capture (paidAmount == 0): scheduled post-advance balance quote (finalAmount - advanceAmount).
     */
    public BigDecimal getEffectiveRemainingAmount() {
        if (paidAmount != null && paidAmount.compareTo(BigDecimal.ZERO) > 0) {
            return finalAmount.subtract(paidAmount).max(BigDecimal.ZERO);
        }
        return remainingAmount;
    }

    public void cancel(String reason, Long actorUserId, Instant cancelledAt) {
        if (status.isTerminal()) {
            throw new InvalidRequestException("Booking is already in terminal status: " + status + ".");
        }
        if (reason == null || reason.isBlank()) {
            throw new InvalidRequestException("Cancellation reason is required.");
        }
        this.status = BookingStatus.CANCELLED;
        this.cancellationReason = reason.trim();
        this.cancelledByUserId = actorUserId;
        this.cancelledAt = cancelledAt != null ? cancelledAt : Instant.now();
    }

    public void expire(String reason, Instant expiredAt) {
        if (status != BookingStatus.PENDING_PAYMENT) {
            throw new InvalidRequestException("Only PENDING_PAYMENT bookings can expire.");
        }
        this.status = BookingStatus.EXPIRED;
        this.cancellationReason = reason;
        this.cancelledAt = expiredAt != null ? expiredAt : Instant.now();
    }

    public Long getVersion() {
        return version;
    }

    public String getBookingReference() {
        return bookingReference;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public Ride getRide() {
        return ride;
    }

    public PassengerProfile getPassengerProfile() {
        return passengerProfile;
    }

    public RideOptionType getRideOptionType() {
        return rideOptionType;
    }

    public int getRequestedSeats() {
        return requestedSeats;
    }

    public int getSeatsBooked() {
        return seatsBooked;
    }

    public int getLuggageBagsBooked() {
        return luggageBagsBooked;
    }

    public BigDecimal getUnitFare() {
        return unitFare;
    }

    public BigDecimal getOriginalAmount() {
        return originalAmount;
    }

    public String getDiscountCode() {
        return discountCode;
    }

    public BigDecimal getDiscountPercent() {
        return discountPercent;
    }

    public BigDecimal getDiscountAmount() {
        return discountAmount;
    }

    public BigDecimal getFinalAmount() {
        return finalAmount;
    }

    public BigDecimal getAdvanceAmount() {
        return advanceAmount;
    }

    public BigDecimal getRemainingAmount() {
        return remainingAmount;
    }

    public BigDecimal getPaidAmount() {
        return paidAmount;
    }

    public BookingStatus getStatus() {
        return status;
    }

    public Instant getPaymentExpiresAt() {
        return paymentExpiresAt;
    }

    public Instant getConfirmedAt() {
        return confirmedAt;
    }

    public Instant getCancelledAt() {
        return cancelledAt;
    }

    public String getCancellationReason() {
        return cancellationReason;
    }

    public Long getCancelledByUserId() {
        return cancelledByUserId;
    }
}
