package com.ridemitra.backend.dto;

import com.ridemitra.backend.entity.PassengerProfile;
import com.ridemitra.backend.entity.User;
import com.ridemitra.backend.entity.enums.UserStatus;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Sanitized passenger overview for Admin management endpoints.
 */
public record AdminPassengerResponse(
        Long userId,
        Long passengerProfileId,
        String fullName,
        String email,
        String phoneNumber,
        UserStatus accountStatus,
        String preferredAirportCode,
        String emergencyContactName,
        String emergencyContactPhone,
        boolean identityVerified,
        BigDecimal averageRating,
        int completedRidesCount,
        Instant createdAt,
        Instant updatedAt
) {
    public static AdminPassengerResponse from(PassengerProfile profile) {
        User user = profile.getUser();
        return new AdminPassengerResponse(
                user.getId(),
                profile.getId(),
                user.getFullName(),
                user.getEmail(),
                user.getPhoneNumber(),
                user.getStatus(),
                profile.getPreferredAirportCode(),
                profile.getEmergencyContactName(),
                profile.getEmergencyContactPhone(),
                profile.isIdentityVerified(),
                profile.getAverageRating(),
                profile.getCompletedRidesCount(),
                profile.getCreatedAt(),
                profile.getUpdatedAt()
        );
    }
}
