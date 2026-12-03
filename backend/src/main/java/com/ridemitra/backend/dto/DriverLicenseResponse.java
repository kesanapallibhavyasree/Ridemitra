package com.ridemitra.backend.dto;

import com.ridemitra.backend.entity.DriverProfile;
import com.ridemitra.backend.entity.enums.DriverVerificationStatus;

import java.time.LocalDate;

/**
 * Response DTO exposing a driver's driving licence record and validity.
 */
public record DriverLicenseResponse(
        Long driverProfileId,
        String licenseNumber,
        String licenseCategory,
        LocalDate licenseIssueDate,
        LocalDate licenseExpiryDate,
        String licenseFrontDocumentUrl,
        String licenseBackDocumentUrl,
        boolean expired,
        DriverVerificationStatus verificationStatus
) {
    public static DriverLicenseResponse from(DriverProfile profile, LocalDate referenceDate) {
        LocalDate effectiveDate = referenceDate != null ? referenceDate : LocalDate.now();
        return new DriverLicenseResponse(
                profile.getId(),
                profile.getLicenseNumber(),
                profile.getLicenseCategory(),
                profile.getLicenseIssueDate(),
                profile.getLicenseExpiryDate(),
                profile.getLicenseFrontDocumentUrl(),
                profile.getLicenseBackDocumentUrl(),
                profile.isLicenseExpired(effectiveDate),
                profile.getVerificationStatus()
        );
    }
}
