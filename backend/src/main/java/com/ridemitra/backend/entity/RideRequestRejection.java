package com.ridemitra.backend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;

/**
 * Tracks individual driver rejections of on-demand {@link RideRequest} dispatches so rejected
 * drivers are excluded cleanly without blocking other eligible drivers.
 */
@Entity
@Table(
        name = "ride_request_rejections",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_ride_request_rejection_driver",
                        columnNames = {"ride_request_id", "driver_profile_id"}
                )
        },
        indexes = {
                @Index(name = "idx_ride_req_reject_driver", columnList = "driver_profile_id")
        }
)
public class RideRequestRejection extends BaseEntity {

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "ride_request_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_rejection_ride_request")
    )
    private RideRequest rideRequest;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "driver_profile_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_rejection_driver_profile")
    )
    private DriverProfile driverProfile;

    @Size(max = 255)
    @Column(name = "reason", length = 255)
    private String reason;

    @NotNull
    @Column(name = "rejected_at", nullable = false)
    private Instant rejectedAt;

    protected RideRequestRejection() {
        // Required by JPA
    }

    public RideRequestRejection(RideRequest rideRequest, DriverProfile driverProfile, String reason, Instant rejectedAt) {
        this.rideRequest = rideRequest;
        this.driverProfile = driverProfile;
        this.reason = reason;
        this.rejectedAt = rejectedAt != null ? rejectedAt : Instant.now();
    }

    public RideRequest getRideRequest() { return rideRequest; }
    public DriverProfile getDriverProfile() { return driverProfile; }
    public String getReason() { return reason; }
    public Instant getRejectedAt() { return rejectedAt; }
}
