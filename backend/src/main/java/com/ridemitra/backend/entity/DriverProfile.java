package com.ridemitra.backend.entity;

import com.ridemitra.backend.entity.enums.DriverVerificationStatus;
import com.ridemitra.backend.entity.enums.UserRole;
import com.ridemitra.backend.exception.InvalidRequestException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Locale;

/**
 * Driver-specific profile linked 1:1 to {@link User}.
 * Drivers always start unapproved ({@link DriverVerificationStatus#PENDING_REVIEW})
 * and unavailable until manually approved by an administrator and documents remain valid.
 */
@Entity
@Table(
        name = "driver_profiles",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_driver_profiles_user_id", columnNames = "user_id"),
                @UniqueConstraint(name = "uk_driver_profiles_license_number", columnNames = "license_number")
        }
)
public class DriverProfile extends BaseEntity {

    @NotNull(message = "Associated user is required.")
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "user_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_driver_profile_user")
    )
    private User user;

    @NotBlank(message = "Driving license number is required.")
    @Size(min = 5, max = 50, message = "Driving license number must be between 5 and 50 characters.")
    @Column(name = "license_number", nullable = false, length = 50)
    private String licenseNumber;

    @NotNull(message = "Driving license expiry date is required.")
    @Column(name = "license_expiry_date", nullable = false)
    private LocalDate licenseExpiryDate;

    @NotNull(message = "Verification status is required.")
    @Enumerated(EnumType.STRING)
    @Column(name = "verification_status", nullable = false, length = 30)
    private DriverVerificationStatus verificationStatus = DriverVerificationStatus.PENDING_REVIEW;

    @Column(name = "is_available", nullable = false)
    private boolean available = false;

    @Size(max = 20, message = "PAN number must not exceed 20 characters.")
    @Pattern(
            regexp = "^[A-Z]{5}[0-9]{4}[A-Z]{1}$",
            message = "PAN number must follow standard format (5 letters, 4 digits, 1 letter, e.g. ABCDE1234F)."
    )
    @Column(name = "pan_number", length = 20)
    private String panNumber;

    @Column(name = "date_of_birth")
    private LocalDate dateOfBirth;

    @Size(max = 255, message = "Residential address must not exceed 255 characters.")
    @Column(name = "residential_address", length = 255)
    private String residentialAddress;

    @Size(max = 100, message = "Emergency contact name must not exceed 100 characters.")
    @Column(name = "emergency_contact_name", length = 100)
    private String emergencyContactName;

    @Pattern(
            regexp = "^\\+?[1-9]\\d{7,14}$",
            message = "Emergency contact phone must contain 8 to 15 digits with an optional leading '+'."
    )
    @Column(name = "emergency_contact_phone", length = 20)
    private String emergencyContactPhone;

    @Size(max = 60, message = "Driving license category must not exceed 60 characters.")
    @Column(name = "license_category", length = 60)
    private String licenseCategory;

    @Column(name = "license_issue_date")
    private LocalDate licenseIssueDate;

    @Size(max = 500, message = "Driving license front document URL must not exceed 500 characters.")
    @Column(name = "license_front_document_url", length = 500)
    private String licenseFrontDocumentUrl;

    @Size(max = 500, message = "Driving license back document URL must not exceed 500 characters.")
    @Column(name = "license_back_document_url", length = 500)
    private String licenseBackDocumentUrl;

    @Size(max = 255, message = "Verification notes must not exceed 255 characters.")
    @Column(name = "verification_remarks", length = 255)
    private String verificationRemarks;

    @Column(name = "verified_at")
    private Instant verifiedAt;

    @Column(name = "reviewed_by_admin_id")
    private Long reviewedByAdminId;

    @DecimalMin(value = "0.00", message = "Average rating cannot be negative.")
    @DecimalMax(value = "5.00", message = "Average rating cannot exceed 5.00.")
    @Column(name = "average_rating", precision = 3, scale = 2)
    private BigDecimal averageRating;

    @Min(value = 0, message = "Completed rides count cannot be negative.")
    @Column(name = "completed_rides_count", nullable = false)
    private int completedRidesCount = 0;

    protected DriverProfile() {
        // Required by JPA
    }

    public DriverProfile(User user, String licenseNumber, LocalDate licenseExpiryDate) {
        setUser(user);
        this.licenseNumber = licenseNumber;
        this.licenseExpiryDate = licenseExpiryDate;
        this.verificationStatus = DriverVerificationStatus.PENDING_REVIEW;
        this.available = false;
    }

    public boolean isLicenseExpired(LocalDate referenceDate) {
        LocalDate effectiveDate = referenceDate != null ? referenceDate : LocalDate.now();
        return licenseExpiryDate != null && licenseExpiryDate.isBefore(effectiveDate);
    }

    public boolean isEligibleForDispatch(LocalDate referenceDate) {
        LocalDate effectiveDate = referenceDate != null ? referenceDate : LocalDate.now();
        return verificationStatus == DriverVerificationStatus.APPROVED
                && licenseExpiryDate != null
                && !isLicenseExpired(effectiveDate);
    }

    public void approve(String remarks, Instant verifiedAt) {
        if (licenseExpiryDate == null) {
            throw new InvalidRequestException("Cannot approve driver without a driving license expiry date.");
        }
        if (isLicenseExpired(LocalDate.now())) {
            throw new InvalidRequestException("Cannot approve driver with an expired driving license.");
        }
        this.verificationStatus = DriverVerificationStatus.APPROVED;
        this.verificationRemarks = remarks;
        this.verifiedAt = verifiedAt != null ? verifiedAt : Instant.now();
    }

    public void reject(String reason) {
        this.verificationStatus = DriverVerificationStatus.REJECTED;
        this.verificationRemarks = reason;
        this.available = false;
        this.verifiedAt = null;
    }

    public void markExpired(String reason) {
        this.verificationStatus = DriverVerificationStatus.EXPIRED;
        this.verificationRemarks = reason;
        this.available = false;
    }

    public void suspend(String reason) {
        this.verificationStatus = DriverVerificationStatus.SUSPENDED;
        this.verificationRemarks = reason;
        this.available = false;
    }

    /**
     * Resets verification status back to PENDING_REVIEW when a driver modifies
     * driving licence or compliance-critical details, ensuring re-verification before dispatch.
     */
    public void resetVerificationForReReview(String remarks) {
        this.verificationStatus = DriverVerificationStatus.PENDING_REVIEW;
        this.available = false;
        this.verifiedAt = null;
        this.verificationRemarks = remarks;
    }

    public User getUser() {
        return user;
    }

    public void setUser(User user) {
        if (user == null) {
            throw new InvalidRequestException("Driver profile must be associated with a user.");
        }
        if (user.getRole() != UserRole.DRIVER) {
            throw new InvalidRequestException("Driver profile requires a user with DRIVER role.");
        }
        this.user = user;
    }

    public String getLicenseNumber() {
        return licenseNumber;
    }

    public void setLicenseNumber(String licenseNumber) {
        this.licenseNumber = licenseNumber;
    }

    public LocalDate getLicenseExpiryDate() {
        return licenseExpiryDate;
    }

    public void setLicenseExpiryDate(LocalDate licenseExpiryDate) {
        this.licenseExpiryDate = licenseExpiryDate;
        if (licenseExpiryDate == null || isLicenseExpired(LocalDate.now())) {
            this.available = false;
        }
    }

    public DriverVerificationStatus getVerificationStatus() {
        return verificationStatus;
    }

    public void setVerificationStatus(DriverVerificationStatus verificationStatus) {
        if (verificationStatus == DriverVerificationStatus.APPROVED) {
            if (licenseExpiryDate == null || isLicenseExpired(LocalDate.now())) {
                throw new InvalidRequestException(
                        "Cannot approve driver without a valid, non-expired driving license."
                );
            }
            if (this.verifiedAt == null) {
                this.verifiedAt = Instant.now();
            }
        } else {
            this.available = false;
            if (verificationStatus != DriverVerificationStatus.EXPIRED
                    && verificationStatus != DriverVerificationStatus.SUSPENDED) {
                this.verifiedAt = null;
            }
        }
        this.verificationStatus = verificationStatus;
    }

    public boolean isAvailable() {
        return available;
    }

    public void setAvailable(boolean available) {
        if (available && !isEligibleForDispatch(LocalDate.now())) {
            throw new InvalidRequestException(
                    "Driver cannot be marked available until verified as APPROVED with a valid license."
            );
        }
        this.available = available;
    }

    public String getPanNumber() {
        return panNumber;
    }

    public void setPanNumber(String panNumber) {
        this.panNumber = panNumber == null ? null : panNumber.trim().toUpperCase(Locale.ROOT);
    }

    public String getMaskedPanNumber() {
        if (panNumber == null || panNumber.isBlank()) {
            return null;
        }
        String trimmed = panNumber.trim();
        if (trimmed.length() <= 4) {
            return "XXXX";
        }
        return "XXXXXX" + trimmed.substring(trimmed.length() - 4);
    }

    public LocalDate getDateOfBirth() {
        return dateOfBirth;
    }

    public void setDateOfBirth(LocalDate dateOfBirth) {
        this.dateOfBirth = dateOfBirth;
    }

    public String getResidentialAddress() {
        return residentialAddress;
    }

    public void setResidentialAddress(String residentialAddress) {
        this.residentialAddress = residentialAddress;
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

    public String getLicenseCategory() {
        return licenseCategory;
    }

    public void setLicenseCategory(String licenseCategory) {
        this.licenseCategory = licenseCategory;
    }

    public LocalDate getLicenseIssueDate() {
        return licenseIssueDate;
    }

    public void setLicenseIssueDate(LocalDate licenseIssueDate) {
        this.licenseIssueDate = licenseIssueDate;
    }

    public String getLicenseFrontDocumentUrl() {
        return licenseFrontDocumentUrl;
    }

    public void setLicenseFrontDocumentUrl(String licenseFrontDocumentUrl) {
        this.licenseFrontDocumentUrl = licenseFrontDocumentUrl;
    }

    public String getLicenseBackDocumentUrl() {
        return licenseBackDocumentUrl;
    }

    public void setLicenseBackDocumentUrl(String licenseBackDocumentUrl) {
        this.licenseBackDocumentUrl = licenseBackDocumentUrl;
    }

    public String getVerificationRemarks() {
        return verificationRemarks;
    }

    public void setVerificationRemarks(String verificationRemarks) {
        this.verificationRemarks = verificationRemarks;
    }

    public Instant getVerifiedAt() {
        return verifiedAt;
    }

    public Long getReviewedByAdminId() {
        return reviewedByAdminId;
    }

    public void setReviewedByAdminId(Long reviewedByAdminId) {
        this.reviewedByAdminId = reviewedByAdminId;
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
