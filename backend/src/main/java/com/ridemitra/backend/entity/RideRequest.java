package com.ridemitra.backend.entity;

import com.ridemitra.backend.entity.enums.RideOptionType;
import com.ridemitra.backend.entity.enums.RideRequestStatus;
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
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * On-demand passenger airport ride request created when no pre-scheduled matching driver ride is available (Path 2).
 * Captures the 10% advance deposit before dispatching to eligible drivers and converts atomically into a
 * confirmed {@link Booking} once a single eligible driver accepts under pessimistic locking.
 */
@Entity
@Table(
        name = "ride_requests",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_ride_requests_reference", columnNames = "request_reference"),
                @UniqueConstraint(name = "uk_ride_requests_idempotency_key", columnNames = "idempotency_key")
        },
        indexes = {
                @Index(name = "idx_ride_requests_passenger_status", columnList = "passenger_profile_id, status"),
                @Index(name = "idx_ride_requests_status_deadline", columnList = "status, advance_paid, allocation_expires_at"),
                @Index(name = "idx_ride_requests_payment_expiry", columnList = "status, advance_paid, payment_expires_at")
        }
)
public class RideRequest extends BaseEntity {

    @Version
    @Column(name = "version", nullable = false)
    private Long version = 0L;

    @NotBlank
    @Size(max = 32)
    @Column(name = "request_reference", nullable = false, length = 32)
    private String requestReference;

    @NotBlank
    @Size(max = 64)
    @Column(name = "idempotency_key", nullable = false, length = 64)
    private String idempotencyKey;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "passenger_profile_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_ride_request_passenger_profile")
    )
    private PassengerProfile passengerProfile;

    @NotBlank
    @Size(max = 10)
    @Column(name = "source_airport_code", nullable = false, length = 10)
    private String sourceAirportCode;

    @Size(max = 120)
    @Column(name = "source_airport_name", length = 120)
    private String sourceAirportName;

    @NotBlank
    @Size(max = 80)
    @Column(name = "pickup_terminal", nullable = false, length = 80)
    private String pickupTerminal;

    @Size(max = 80)
    @Column(name = "pickup_pillar", length = 80)
    private String pickupPillar;

    @NotBlank
    @Size(max = 150)
    @Column(name = "destination_name", nullable = false, length = 150)
    private String destinationName;

    @NotBlank
    @Size(max = 120)
    @Column(name = "destination_locality", nullable = false, length = 120)
    private String destinationLocality;

    @Column(name = "destination_latitude")
    private Double destinationLatitude;

    @Column(name = "destination_longitude")
    private Double destinationLongitude;

    @Column(name = "estimated_distance_km", precision = 6, scale = 2)
    private BigDecimal estimatedDistanceKm;

    @Column(name = "estimated_duration_minutes")
    private Integer estimatedDurationMinutes;

    @NotNull
    @Column(name = "departure_time", nullable = false)
    private Instant departureTime;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "ride_option_type", nullable = false, length = 20)
    private RideOptionType rideOptionType;

    @Min(1)
    @Max(7)
    @Column(name = "requested_seats", nullable = false)
    private int requestedSeats;

    @Min(1)
    @Max(3)
    @Column(name = "sharing_passenger_count", nullable = false)
    private int sharingPassengerCount;

    @Min(0)
    @Max(6)
    @Column(name = "required_luggage_bags", nullable = false)
    private int requiredLuggageBags;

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

    @Column(name = "advance_paid", nullable = false)
    private boolean advancePaid = false;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 35)
    private RideRequestStatus status = RideRequestStatus.DRIVER_ALLOCATION_PENDING;

    @NotNull
    @Column(name = "payment_expires_at", nullable = false)
    private Instant paymentExpiresAt;

    @Column(name = "allocation_expires_at")
    private Instant allocationExpiresAt;

    @Column(name = "advance_paid_at")
    private Instant advancePaidAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(
            name = "assigned_driver_profile_id",
            foreignKey = @ForeignKey(name = "fk_ride_request_assigned_driver")
    )
    private DriverProfile assignedDriverProfile;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(
            name = "assigned_vehicle_id",
            foreignKey = @ForeignKey(name = "fk_ride_request_assigned_vehicle")
    )
    private Vehicle assignedVehicle;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(
            name = "assigned_ride_id",
            foreignKey = @ForeignKey(name = "fk_ride_request_assigned_ride")
    )
    private Ride assignedRide;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(
            name = "converted_booking_id",
            foreignKey = @ForeignKey(name = "fk_ride_request_converted_booking")
    )
    private Booking convertedBooking;

    @Column(name = "assigned_at")
    private Instant assignedAt;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @Size(max = 255)
    @Column(name = "cancellation_reason", length = 255)
    private String cancellationReason;

    @Column(name = "cancelled_by_user_id")
    private Long cancelledByUserId;

    @Size(max = 500)
    @Column(name = "notes", length = 500)
    private String notes;

    protected RideRequest() {
        // Required by JPA
    }

    public RideRequest(
            String requestReference,
            String idempotencyKey,
            PassengerProfile passengerProfile,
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
            Instant paymentExpiresAt,
            String notes
    ) {
        this.requestReference = requestReference;
        this.idempotencyKey = idempotencyKey;
        this.passengerProfile = passengerProfile;
        this.sourceAirportCode = sourceAirportCode;
        this.sourceAirportName = sourceAirportName;
        this.pickupTerminal = pickupTerminal;
        this.pickupPillar = pickupPillar;
        this.destinationName = destinationName;
        this.destinationLocality = destinationLocality;
        this.destinationLatitude = destinationLatitude;
        this.destinationLongitude = destinationLongitude;
        this.estimatedDistanceKm = estimatedDistanceKm;
        this.estimatedDurationMinutes = estimatedDurationMinutes;
        this.departureTime = departureTime;
        this.rideOptionType = rideOptionType;
        this.requestedSeats = requestedSeats;
        this.sharingPassengerCount = sharingPassengerCount;
        this.requiredLuggageBags = requiredLuggageBags;
        this.unitFare = unitFare;
        this.originalAmount = originalAmount;
        this.discountCode = discountCode;
        this.discountPercent = discountPercent != null ? discountPercent : BigDecimal.ZERO;
        this.discountAmount = discountAmount != null ? discountAmount : BigDecimal.ZERO;
        this.finalAmount = finalAmount;
        this.advanceAmount = advanceAmount;
        this.remainingAmount = remainingAmount;
        this.paidAmount = BigDecimal.ZERO;
        this.advancePaid = false;
        this.status = RideRequestStatus.DRIVER_ALLOCATION_PENDING;
        this.paymentExpiresAt = paymentExpiresAt;
        this.notes = notes;
    }

    public boolean isPaymentExpired(Instant referenceTime) {
        Instant effective = referenceTime != null ? referenceTime : Instant.now();
        return status == RideRequestStatus.DRIVER_ALLOCATION_PENDING
                && !advancePaid
                && effective.isAfter(paymentExpiresAt);
    }

    public boolean isAllocationExpired(Instant referenceTime) {
        Instant effective = referenceTime != null ? referenceTime : Instant.now();
        return status == RideRequestStatus.DRIVER_ALLOCATION_PENDING
                && advancePaid
                && allocationExpiresAt != null
                && effective.isAfter(allocationExpiresAt);
    }

    public void recordAdvancePayment(BigDecimal capturedAmount, Instant paidAt, Instant allocationDeadline) {
        if (status != RideRequestStatus.DRIVER_ALLOCATION_PENDING) {
            throw new InvalidRequestException("Cannot record advance payment when request status is " + status + ".");
        }
        if (capturedAmount == null || capturedAmount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidRequestException("Captured advance amount must be positive.");
        }
        if (this.advancePaid) {
            return;
        }
        this.paidAmount = capturedAmount;
        this.remainingAmount = this.finalAmount.subtract(this.paidAmount).max(BigDecimal.ZERO);
        this.advancePaid = true;
        this.advancePaidAt = paidAt != null ? paidAt : Instant.now();
        this.allocationExpiresAt = allocationDeadline;
    }

    public void assignDriverAndBooking(
            DriverProfile driverProfile,
            Vehicle vehicle,
            Ride assignedRide,
            Booking convertedBooking,
            Instant assignedAt
    ) {
        if (status != RideRequestStatus.DRIVER_ALLOCATION_PENDING) {
            throw new InvalidRequestException("Ride request has already been processed (current status: " + status + ").");
        }
        if (!advancePaid) {
            throw new InvalidRequestException("10% advance payment must be completed before a driver can accept this ride request.");
        }
        this.status = RideRequestStatus.ASSIGNED;
        this.assignedDriverProfile = driverProfile;
        this.assignedVehicle = vehicle;
        this.assignedRide = assignedRide;
        this.convertedBooking = convertedBooking;
        this.assignedAt = assignedAt != null ? assignedAt : Instant.now();
    }

    public void cancel(String reason, Long actorUserId, Instant cancelledAt) {
        if (status.isTerminal()) {
            throw new InvalidRequestException("Ride request is already in terminal status: " + status + ".");
        }
        if (reason == null || reason.isBlank()) {
            throw new InvalidRequestException("Cancellation reason is required.");
        }
        this.status = RideRequestStatus.CANCELLED;
        this.cancellationReason = reason.trim();
        this.cancelledByUserId = actorUserId;
        this.cancelledAt = cancelledAt != null ? cancelledAt : Instant.now();
    }

    public void expireUnpaid(String reason, Instant expiredAt) {
        if (status != RideRequestStatus.DRIVER_ALLOCATION_PENDING || advancePaid) {
            throw new InvalidRequestException("Only unpaid pending ride requests can expire as UNPAID.");
        }
        this.status = RideRequestStatus.EXPIRED_UNPAID;
        this.cancellationReason = reason;
        this.cancelledAt = expiredAt != null ? expiredAt : Instant.now();
    }

    public void expireNoDriver(String reason, Instant expiredAt) {
        if (status != RideRequestStatus.DRIVER_ALLOCATION_PENDING || !advancePaid) {
            throw new InvalidRequestException("Only paid allocation-pending ride requests can expire due to no driver acceptance.");
        }
        this.status = RideRequestStatus.EXPIRED_NO_DRIVER;
        this.cancellationReason = reason;
        this.cancelledAt = expiredAt != null ? expiredAt : Instant.now();
    }

    public Long getVersion() { return version; }
    public String getRequestReference() { return requestReference; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public PassengerProfile getPassengerProfile() { return passengerProfile; }
    public String getSourceAirportCode() { return sourceAirportCode; }
    public String getSourceAirportName() { return sourceAirportName; }
    public String getPickupTerminal() { return pickupTerminal; }
    public String getPickupPillar() { return pickupPillar; }
    public String getDestinationName() { return destinationName; }
    public String getDestinationLocality() { return destinationLocality; }
    public Double getDestinationLatitude() { return destinationLatitude; }
    public Double getDestinationLongitude() { return destinationLongitude; }
    public BigDecimal getEstimatedDistanceKm() { return estimatedDistanceKm; }
    public Integer getEstimatedDurationMinutes() { return estimatedDurationMinutes; }
    public Instant getDepartureTime() { return departureTime; }
    public RideOptionType getRideOptionType() { return rideOptionType; }
    public int getRequestedSeats() { return requestedSeats; }
    public int getSharingPassengerCount() { return sharingPassengerCount; }
    public int getRequiredLuggageBags() { return requiredLuggageBags; }
    public BigDecimal getUnitFare() { return unitFare; }
    public BigDecimal getOriginalAmount() { return originalAmount; }
    public String getDiscountCode() { return discountCode; }
    public BigDecimal getDiscountPercent() { return discountPercent; }
    public BigDecimal getDiscountAmount() { return discountAmount; }
    public BigDecimal getFinalAmount() { return finalAmount; }
    public BigDecimal getAdvanceAmount() { return advanceAmount; }
    public BigDecimal getRemainingAmount() { return remainingAmount; }
    public BigDecimal getPaidAmount() { return paidAmount; }
    public boolean isAdvancePaid() { return advancePaid; }
    public RideRequestStatus getStatus() { return status; }
    public Instant getPaymentExpiresAt() { return paymentExpiresAt; }
    public Instant getAllocationExpiresAt() { return allocationExpiresAt; }
    public Instant getAdvancePaidAt() { return advancePaidAt; }
    public DriverProfile getAssignedDriverProfile() { return assignedDriverProfile; }
    public Vehicle getAssignedVehicle() { return assignedVehicle; }
    public Ride getAssignedRide() { return assignedRide; }
    public Booking getConvertedBooking() { return convertedBooking; }
    public Instant getAssignedAt() { return assignedAt; }
    public Instant getCancelledAt() { return cancelledAt; }
    public String getCancellationReason() { return cancellationReason; }
    public Long getCancelledByUserId() { return cancelledByUserId; }
    public String getNotes() { return notes; }
}
