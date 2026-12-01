package com.ridemitra.backend.dto;

import com.ridemitra.backend.entity.enums.DriverVerificationStatus;

import java.time.LocalDate;

/**
 * Response DTO exposing the authenticated driver's driving licence record and validity.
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
) {}
