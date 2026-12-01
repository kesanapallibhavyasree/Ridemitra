package com.ridemitra.backend.dto;

import com.ridemitra.backend.entity.enums.UserRole;
import com.ridemitra.backend.entity.enums.UserStatus;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Response DTO containing sanitized passenger account and profile details.
 * Never exposes password hashes or security tokens.
 */
public record PassengerProfileResponse(
        Long userId,
        Long profileId,
        String fullName,
        String email,
        String phoneNumber,
        UserRole role,
        UserStatus status,
        String preferredAirportCode,
        String emergencyContactName,
        String emergencyContactPhone,
        boolean identityVerified,
        BigDecimal averageRating,
        int completedRidesCount,
        Instant createdAt,
        Instant updatedAt
) {}
