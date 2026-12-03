package com.ridemitra.backend.dto;

import com.ridemitra.backend.entity.enums.UserRole;
import com.ridemitra.backend.entity.enums.UserStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * Complete sanitized driver inspection view for Admin review, combining user account,
 * driver KYC profile (masked PAN), driving licence, registered vehicle, and compliance status.
 */
public record AdminDriverDetailResponse(
        Long userId,
        Long driverProfileId,
        String fullName,
        String email,
        String phoneNumber,
        UserRole role,
        UserStatus accountStatus,
        LocalDate dateOfBirth,
        String residentialAddress,
        String emergencyContactName,
        String emergencyContactPhone,
        String panNumberMasked,
        BigDecimal averageRating,
        int completedRidesCount,
        Long reviewedByAdminId,
        DriverVerificationStatusResponse verification,
        DriverLicenseResponse license,
        VehicleResponse vehicle,
        Instant createdAt,
        Instant updatedAt
) {}
