package com.ridemitra.backend.entity;

import com.ridemitra.backend.entity.enums.UserRole;
import com.ridemitra.backend.exception.InvalidRequestException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/**
 * Passenger-specific profile linked 1:1 to {@link User}.
 */
@Entity
@Table(
        name = "passenger_profiles",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_passenger_profiles_user_id", columnNames = "user_id")
        }
)
public class PassengerProfile extends BaseEntity {

    @NotNull(message = "Associated user is required.")
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "user_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_passenger_profile_user")
    )
    private User user;

    @Size(max = 10, message = "Preferred airport code must not exceed 10 characters.")
    @Column(name = "preferred_airport_code", length = 10)
    private String preferredAirportCode;

    @Size(max = 100, message = "Emergency contact name must not exceed 100 characters.")
    @Column(name = "emergency_contact_name", length = 100)
    private String emergencyContactName;

    @Pattern(
            regexp = "^\\+?[1-9]\\d{7,14}$",
            message = "Emergency contact phone must contain 8 to 15 digits with an optional leading '+'."
    )
    @Column(name = "emergency_contact_phone", length = 20)
    private String emergencyContactPhone;

    @Column(name = "identity_verified", nullable = false)
    private boolean identityVerified = false;

    @DecimalMin(value = "0.00", message = "Average rating cannot be negative.")
    @DecimalMax(value = "5.00", message = "Average rating cannot exceed 5.00.")
    @Column(name = "average_rating", precision = 3, scale = 2)
    private BigDecimal averageRating;

    @Min(value = 0, message = "Completed rides count cannot be negative.")
    @Column(name = "completed_rides_count", nullable = false)
    private int completedRidesCount = 0;

    protected PassengerProfile() {
        // Required by JPA
    }

    public PassengerProfile(User user) {
        setUser(user);
    }

    public User getUser() {
        return user;
    }

    public void setUser(User user) {
        if (user == null) {
            throw new InvalidRequestException("Passenger profile must be associated with a user.");
        }
        if (user.getRole() != UserRole.PASSENGER) {
            throw new InvalidRequestException("Passenger profile requires a user with PASSENGER role.");
        }
        this.user = user;
    }

    public String getPreferredAirportCode() {
        return preferredAirportCode;
    }

    public void setPreferredAirportCode(String preferredAirportCode) {
        this.preferredAirportCode = preferredAirportCode;
    }

    public String getEmergencyContactName() {
        return emergencyContactName;
    }

    public void setEmergencyContactName(String emergencyContactName) {
        this.emergencyContactName = emergencyContactName;
    }

    public String getEmergencyContactPhone() {
        return emergencyContactPhone;
    }

    public void setEmergencyContactPhone(String emergencyContactPhone) {
        this.emergencyContactPhone = emergencyContactPhone;
    }

    public boolean isIdentityVerified() {
        return identityVerified;
    }

    public void setIdentityVerified(boolean identityVerified) {
        this.identityVerified = identityVerified;
    }

    public BigDecimal getAverageRating() {
        return averageRating;
    }

    public void setAverageRating(BigDecimal averageRating) {
        this.averageRating = averageRating;
    }

    public int getCompletedRidesCount() {
        return completedRidesCount;
    }

    public void setCompletedRidesCount(int completedRidesCount) {
        this.completedRidesCount = completedRidesCount;
    }
}
