package com.ridemitra.backend.dto;

import com.ridemitra.backend.entity.User;
import com.ridemitra.backend.entity.enums.UserRole;
import com.ridemitra.backend.entity.enums.UserStatus;

import java.time.Instant;

/**
 * Sanitized user summary exposed to authenticated administrators.
 * Never includes password hashes, JWT secrets, or refresh tokens.
 */
public record AdminUserResponse(
        Long userId,
        String fullName,
        String email,
        String phoneNumber,
        UserRole role,
        UserStatus status,
        Instant createdAt,
        Instant updatedAt
) {
    public static AdminUserResponse from(User user) {
        return new AdminUserResponse(
                user.getId(),
                user.getFullName(),
                user.getEmail(),
                user.getPhoneNumber(),
                user.getRole(),
                user.getStatus(),
                user.getCreatedAt(),
                user.getUpdatedAt()
        );
    }
}
