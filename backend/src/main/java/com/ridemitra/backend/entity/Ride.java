package com.ridemitra.backend.entity;

import com.ridemitra.backend.entity.enums.RideStatus;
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
import jakarta.persistence.Version;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Locale;

/**
 * Scheduled airport carpool ride offered by an eligible driver using their registered vehicle.
 * Uses optimistic locking (@Version) and strict N-1 seat capacity invariants to support
 * Phase 5.10 matching and Phase 5.11 concurrent seat reservations.
 */
@Entity
@Table(
        name = "rides",
        indexes = {
                @Index(name = "idx_rides_driver_departure", columnList = "driver_profile_id, departure_time"),
                @Index(name = "idx_rides_search", columnList = "source_airport_code, status, departure_time")
        }
)
public class Ride extends BaseEntity {

    @Version
    @Column(name = "version", nullable = false)
    private Long version = 0L;

    @NotNull(message = "Driver profile is required.")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "driver_profile_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_ride_driver_profile")
    )
    private DriverProfile driverProfile;

    @NotNull(message = "Vehicle is required.")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "vehicle_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_ride_vehicle")
    )
    private Vehicle vehicle;

    @NotBlank(message = "Source airport code is required.")
    @Pattern(
            regexp = "^[A-Z0-9]{3,10}$",
            message = "Source airport code must be 3 to 10 uppercase alphanumeric characters."
    )
    @Column(name = "source_airport_code", nullable = false, length = 10)
    private String sourceAirportCode;

    @Size(max = 120, message = "Source airport name must not exceed 120 characters.")
    @Column(name = "source_airport_name", length = 120)
    private String sourceAirportName;

    @NotBlank(message = "Pickup terminal is required.")
    @Size(min = 2, max = 80, message = "Pickup terminal must be between 2 and 80 characters.")
    @Column(name = "pickup_terminal", nullable = false, length = 80)
    private String pickupTerminal;

    @Size(max = 80, message = "Pickup pillar must not exceed 80 characters.")
    @Column(name = "pickup_pillar", length = 80)
    private String pickupPillar;

    @NotBlank(message = "Destination name is required.")
    @Size(min = 2, max = 150, message = "Destination name must be between 2 and 150 characters.")
    @Column(name = "destination_name", nullable = false, length = 150)
    private String destinationName;

    @NotBlank(message = "Destination locality is required.")
    @Size(min = 2, max = 120, message = "Destination locality must be between 2 and 120 characters.")
    @Column(name = "destination_locality", nullable = false, length = 120)
    private String destinationLocality;

    @DecimalMin(value = "-90.0", message = "Destination latitude must be >= -90.0.")
    @DecimalMax(value = "90.0", message = "Destination latitude must be <= 90.0.")
    @Column(name = "destination_latitude")
    private Double destinationLatitude;

    @DecimalMin(value = "-180.0", message = "Destination longitude must be >= -180.0.")
    @DecimalMax(value = "180.0", message = "Destination longitude must be <= 180.0.")
    @Column(name = "destination_longitude")
    private Double destinationLongitude;

    @DecimalMin(value = "0.10", message = "Estimated distance must be positive.")
    @Column(name = "estimated_distance_km", precision = 6, scale = 2)
    private BigDecimal estimatedDistanceKm;

    @Min(value = 1, message = "Estimated duration must be at least 1 minute.")
    @Max(value = 1440, message = "Estimated duration must not exceed 1440 minutes.")
    @Column(name = "estimated_duration_minutes")
    private Integer estimatedDurationMinutes;

    @NotNull(message = "Departure time is required.")
    @Column(name = "departure_time", nullable = false)
    private Instant departureTime;

    @Min(value = 1, message = "Total offered seats must be at least 1.")
    @Max(value = 7, message = "Total offered seats must not exceed 7.")
    @Column(name = "total_offered_seats", nullable = false)
    private int totalOfferedSeats;

    @Min(value = 0, message = "Available seats cannot be negative.")
    @Column(name = "available_seats", nullable = false)
    private int availableSeats;

    @Min(value = 0, message = "Available luggage bags cannot be negative.")
    @Max(value = 6, message = "Available luggage bags must not exceed 6.")
    @Column(name = "available_luggage_bags", nullable = false)
    private int availableLuggageBags;

    @NotNull(message = "Fare per passenger is required.")
    @DecimalMin(value = "1.00", message = "Fare per passenger must be at least 1.00.")
    @Column(name = "fare_per_passenger", nullable = false, precision = 10, scale = 2)
    private BigDecimal farePerPassenger;

    @NotNull(message = "Ride status is required.")
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private RideStatus status = RideStatus.SCHEDULED;

    @Size(max = 500, message = "Ride notes must not exceed 500 characters.")
    @Column(name = "ride_notes", length = 500)
    private String rideNotes;

    @Size(max = 255, message = "Cancellation reason must not exceed 255 characters.")
    @Column(name = "cancellation_reason", length = 255)
    private String cancellationReason;

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    protected Ride() {
        // Required by JPA
    }

    public Ride(
            DriverProfile driverProfile,
            Vehicle vehicle,
            String sourceAirportCode,
            String sourceAirportName,
            String pickupTerminal,
            String pickupPillar,
            String destinationName,
            String destinationLocality,
            Instant departureTime,
            int totalOfferedSeats,
            int availableLuggageBags,
            BigDecimal farePerPassenger,
            String rideNotes
    ) {
        if (driverProfile == null) {
            throw new InvalidRequestException("Driver profile is required to create a ride.");
        }
        if (vehicle == null) {
            throw new InvalidRequestException("Vehicle is required to create a ride.");
        }
        if (vehicle.getDriverProfile() == null
                || !vehicle.getDriverProfile().getId().equals(driverProfile.getId())) {
            throw new InvalidRequestException("Assigned vehicle must belong to the authenticated driver.");
        }

        this.driverProfile = driverProfile;
        this.vehicle = vehicle;
        setSourceAirportCode(sourceAirportCode);
        this.sourceAirportName = sourceAirportName;
        this.pickupTerminal = pickupTerminal;
        this.pickupPillar = pickupPillar;
        this.destinationName = destinationName;
        this.destinationLocality = destinationLocality;
        this.departureTime = departureTime;
        validateSeatCapacity(totalOfferedSeats);
        validateLuggageCapacity(availableLuggageBags);
        validateFare(farePerPassenger);
        this.totalOfferedSeats = totalOfferedSeats;
        this.availableSeats = totalOfferedSeats;
        this.availableLuggageBags = availableLuggageBags;
        this.farePerPassenger = farePerPassenger;
        this.rideNotes = rideNotes;
        this.status = RideStatus.SCHEDULED;
    }

    /**
     * Adjusts total offered seats while preserving already reserved seats (totalOfferedSeats - availableSeats)
     * and keeping status synchronized between SCHEDULED and FULL.
     */
    public void reconfigureOfferedSeats(int newTotalOfferedSeats) {
        assertEditable("seat configuration");
        validateSeatCapacity(newTotalOfferedSeats);
        int reservedSeats = getReservedSeatsCount();
        if (newTotalOfferedSeats < reservedSeats) {
            throw new InvalidRequestException(
                    String.format(
                            "Total offered seats (%d) cannot be less than already reserved seats (%d).",
                            newTotalOfferedSeats,
                            reservedSeats
                    )
            );
        }
        this.totalOfferedSeats = newTotalOfferedSeats;
        this.availableSeats = newTotalOfferedSeats - reservedSeats;
        syncSeatAvailabilityStatus();
    }

    /**
     * Reserves seats safely for Phase 5.11 booking operations.
     */
    public void reserveSeats(int seatsToReserve) {
        if (status != RideStatus.SCHEDULED) {
            throw new InvalidRequestException("Seats can only be reserved on a SCHEDULED ride.");
        }
        if (seatsToReserve < 1) {
            throw new InvalidRequestException("At least 1 seat must be reserved.");
        }
        if (seatsToReserve > availableSeats) {
            throw new InvalidRequestException("Requested seats exceed currently available seats.");
        }
        this.availableSeats -= seatsToReserve;
        syncSeatAvailabilityStatus();
    }

    /**
     * Releases previously reserved seats safely for Phase 5.11 booking cancellations.
     */
    public void releaseSeats(int seatsToRelease) {
        if (!status.isEditable()) {
            throw new InvalidRequestException("Seats can only be released on an active SCHEDULED or FULL ride.");
        }
        if (seatsToRelease < 1) {
            throw new InvalidRequestException("At least 1 seat must be released.");
        }
        if (this.availableSeats + seatsToRelease > this.totalOfferedSeats) {
            throw new InvalidRequestException("Released seats cannot exceed total offered seats.");
        }
        this.availableSeats += seatsToRelease;
        syncSeatAvailabilityStatus();
    }

    /**
     * Atomically reserves both seats and luggage capacity for Phase 5.11 booking creation.
     */
    public void reserveCapacity(int seatsToReserve, int luggageBagsToReserve) {
        if (luggageBagsToReserve < 0) {
            throw new InvalidRequestException("Luggage bags to reserve cannot be negative.");
        }
        if (luggageBagsToReserve > this.availableLuggageBags) {
            throw new InvalidRequestException("Requested luggage bags exceed currently available luggage capacity.");
        }
        reserveSeats(seatsToReserve);
        this.availableLuggageBags -= luggageBagsToReserve;
    }

    /**
     * Atomically releases reserved seats and luggage capacity when a booking is cancelled,
     * payment fails, or a pending booking expires.
     */
    public void releaseCapacity(int seatsToRelease, int luggageBagsToRelease) {
        if (luggageBagsToRelease < 0) {
            throw new InvalidRequestException("Luggage bags to release cannot be negative.");
        }
        releaseSeats(seatsToRelease);
        int maxLuggage = vehicle.getLuggageCapacityBags();
        this.availableLuggageBags = Math.min(maxLuggage, this.availableLuggageBags + luggageBagsToRelease);
    }

    public void updateLuggageCapacity(int newAvailableLuggageBags) {
        assertEditable("luggage capacity");
        validateLuggageCapacity(newAvailableLuggageBags);
        this.availableLuggageBags = newAvailableLuggageBags;
    }

    public void updateFarePerPassenger(BigDecimal newFarePerPassenger) {
        assertEditable("fare");
        validateFare(newFarePerPassenger);
        this.farePerPassenger = newFarePerPassenger;
    }

    public void startRide(Instant startedAt) {
        if (status != RideStatus.SCHEDULED && status != RideStatus.FULL) {
            throw new InvalidRequestException(
                    "Only SCHEDULED or FULL rides can transition to IN_PROGRESS (current: " + status + ")."
            );
        }
        this.status = RideStatus.IN_PROGRESS;
        this.startedAt = startedAt != null ? startedAt : Instant.now();
    }

    public void completeRide(Instant completedAt) {
        if (status != RideStatus.IN_PROGRESS) {
            throw new InvalidRequestException(
                    "Only IN_PROGRESS rides can transition to COMPLETED (current: " + status + ")."
            );
        }
        this.status = RideStatus.COMPLETED;
        this.completedAt = completedAt != null ? completedAt : Instant.now();
    }

    public void cancelRide(String reason, Instant cancelledAt) {
        if (status.isTerminal()) {
            throw new InvalidRequestException("Ride is already in terminal status: " + status + ".");
        }
        if (status == RideStatus.IN_PROGRESS) {
            throw new InvalidRequestException("An IN_PROGRESS ride cannot be cancelled.");
        }
        if (reason == null || reason.isBlank()) {
            throw new InvalidRequestException("Cancellation reason is required.");
        }
        this.status = RideStatus.CANCELLED;
        this.cancellationReason = reason.trim();
        this.cancelledAt = cancelledAt != null ? cancelledAt : Instant.now();
    }

    public void assertEditable(String operationLabel) {
        if (!status.isEditable()) {
            throw new InvalidRequestException(
                    "Cannot modify " + operationLabel + " when ride status is " + status + "."
            );
        }
    }

    public int getReservedSeatsCount() {
        return Math.max(0, totalOfferedSeats - availableSeats);
    }

    private void syncSeatAvailabilityStatus() {
        if (this.status == RideStatus.SCHEDULED && this.availableSeats == 0) {
            this.status = RideStatus.FULL;
        } else if (this.status == RideStatus.FULL && this.availableSeats > 0) {
            this.status = RideStatus.SCHEDULED;
        }
    }

    private void validateSeatCapacity(int seats) {
        int maxAllowed = vehicle.getAllowedRideMitraCapacity();
        if (seats < 1) {
            throw new InvalidRequestException("Total offered seats must be at least 1.");
        }
        if (seats > maxAllowed) {
            throw new InvalidRequestException(
                    String.format(
                            "Total offered seats (%d) exceed the vehicle's RideMitra N-1 capacity (%d).",
                            seats,
                            maxAllowed
                    )
            );
        }
    }

    private void validateLuggageCapacity(int luggageBags) {
        int maxLuggage = vehicle.getLuggageCapacityBags();
        if (luggageBags < 0) {
            throw new InvalidRequestException("Available luggage bags cannot be negative.");
        }
        if (luggageBags > maxLuggage) {
            throw new InvalidRequestException(
                    String.format(
                            "Available luggage bags (%d) exceed the vehicle's luggage capacity (%d).",
                            luggageBags,
                            maxLuggage
                    )
            );
        }
    }

    private void validateFare(BigDecimal fare) {
        if (fare == null || fare.compareTo(BigDecimal.ONE) < 0) {
            throw new InvalidRequestException("Fare per passenger must be at least 1.00.");
        }
    }

    public Long getVersion() {
        return version;
    }

    public DriverProfile getDriverProfile() {
        return driverProfile;
    }

    public Vehicle getVehicle() {
        return vehicle;
    }

    public String getSourceAirportCode() {
        return sourceAirportCode;
    }

    public void setSourceAirportCode(String sourceAirportCode) {
        this.sourceAirportCode = sourceAirportCode == null
                ? null
                : sourceAirportCode.trim().toUpperCase(Locale.ROOT);
    }

    public String getSourceAirportName() {
        return sourceAirportName;
    }

    public void setSourceAirportName(String sourceAirportName) {
        this.sourceAirportName = sourceAirportName;
    }

    public String getPickupTerminal() {
        return pickupTerminal;
    }

    public void setPickupTerminal(String pickupTerminal) {
        assertEditable("pickup terminal");
        this.pickupTerminal = pickupTerminal;
    }

    public String getPickupPillar() {
        return pickupPillar;
    }

    public void setPickupPillar(String pickupPillar) {
        assertEditable("pickup pillar");
        this.pickupPillar = pickupPillar;
    }

    public String getDestinationName() {
        return destinationName;
    }

    public void setDestinationName(String destinationName) {
        assertEditable("destination");
        this.destinationName = destinationName;
    }

    public String getDestinationLocality() {
        return destinationLocality;
    }

    public void setDestinationLocality(String destinationLocality) {
        assertEditable("destination locality");
        this.destinationLocality = destinationLocality;
    }

    public Double getDestinationLatitude() {
        return destinationLatitude;
    }

    public void setDestinationLatitude(Double destinationLatitude) {
        this.destinationLatitude = destinationLatitude;
    }

    public Double getDestinationLongitude() {
        return destinationLongitude;
    }

    public void setDestinationLongitude(Double destinationLongitude) {
        this.destinationLongitude = destinationLongitude;
    }

    public BigDecimal getEstimatedDistanceKm() {
        return estimatedDistanceKm;
    }

    public void setEstimatedDistanceKm(BigDecimal estimatedDistanceKm) {
        this.estimatedDistanceKm = estimatedDistanceKm;
    }

    public Integer getEstimatedDurationMinutes() {
        return estimatedDurationMinutes;
    }

    public void setEstimatedDurationMinutes(Integer estimatedDurationMinutes) {
        this.estimatedDurationMinutes = estimatedDurationMinutes;
    }

    public Instant getDepartureTime() {
        return departureTime;
    }

    public void setDepartureTime(Instant departureTime) {
        assertEditable("departure time");
        this.departureTime = departureTime;
    }

    public int getTotalOfferedSeats() {
        return totalOfferedSeats;
    }

    public int getAvailableSeats() {
        return availableSeats;
    }

    public int getAvailableLuggageBags() {
        return availableLuggageBags;
    }

    public BigDecimal getFarePerPassenger() {
        return farePerPassenger;
    }

    public RideStatus getStatus() {
        return status;
    }

    public String getRideNotes() {
        return rideNotes;
    }

    public void setRideNotes(String rideNotes) {
        assertEditable("ride notes");
        this.rideNotes = rideNotes;
    }

    public String getCancellationReason() {
        return cancellationReason;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }

    public Instant getCancelledAt() {
        return cancelledAt;
    }
}
