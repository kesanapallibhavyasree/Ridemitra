package com.ridemitra.backend.dto;

import com.ridemitra.backend.entity.enums.DriverVerificationStatus;
import com.ridemitra.backend.entity.enums.UserRole;
import com.ridemitra.backend.entity.enums.UserStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * Sanitized driver profile response DTO.
 * Never exposes password hashes, refresh tokens, or unmasked PAN numbers.
 */
public record DriverProfileResponse(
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
        DriverVerificationStatus verificationStatus,
        boolean available,
        boolean eligibleForBookings,
        BigDecimal averageRating,
        int completedRidesCount,
        Instant createdAt,
        Instant updatedAt
) {}
