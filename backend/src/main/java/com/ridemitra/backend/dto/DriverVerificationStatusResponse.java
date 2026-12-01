package com.ridemitra.backend.dto;

import com.ridemitra.backend.entity.enums.DriverVerificationStatus;
import com.ridemitra.backend.entity.enums.UserStatus;

import java.time.Instant;
import java.util.List;

/**
 * Response DTO summarizing driver verification status, compliance document validity,
 * and ride-acceptance eligibility.
 */
public record DriverVerificationStatusResponse(
        Long driverProfileId,
        UserStatus accountStatus,
        DriverVerificationStatus verificationStatus,
        boolean available,
        boolean eligibleForDispatch,
        boolean canAcceptRides,
        boolean licenseExpired,
        boolean vehicleRegistered,
        List<String> expiredDocuments,
        List<String> missingRequirements,
        String verificationRemarks,
        Instant verifiedAt
) {}
