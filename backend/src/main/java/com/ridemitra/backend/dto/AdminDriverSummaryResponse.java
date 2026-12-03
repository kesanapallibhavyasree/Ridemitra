package com.ridemitra.backend.dto;

import com.ridemitra.backend.entity.enums.DriverVerificationStatus;
import com.ridemitra.backend.entity.enums.UserStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * Sanitized driver summary for Admin directory and verification queues.
 */
public record AdminDriverSummaryResponse(
        Long userId,
        Long driverProfileId,
        String fullName,
        String email,
        String phoneNumber,
        UserStatus accountStatus,
        DriverVerificationStatus verificationStatus,
        boolean available,
        boolean eligibleForDispatch,
        boolean canAcceptRides,
        String licenseNumber,
        LocalDate licenseExpiryDate,
        boolean licenseExpired,
        String panNumberMasked,
        boolean vehicleRegistered,
        String vehicleRegistrationNumber,
        String vehicleModelSummary,
        boolean hasExpiredVehicleDocuments,
        BigDecimal averageRating,
        int completedRidesCount,
        String verificationRemarks,
        Instant verifiedAt,
        Long reviewedByAdminId,
        Instant createdAt,
        Instant updatedAt
) {}
