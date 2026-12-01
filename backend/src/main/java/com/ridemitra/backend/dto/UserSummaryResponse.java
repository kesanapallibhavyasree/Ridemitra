package com.ridemitra.backend.dto;

import com.ridemitra.backend.entity.enums.UserRole;
import com.ridemitra.backend.entity.enums.UserStatus;

/**
 * Safe user response DTO. NEVER exposes password hashes or sensitive security internal tokens.
 */
public record UserSummaryResponse(
        Long id,
        String fullName,
        String email,
        String phoneNumber,
        UserRole role,
        UserStatus status
) {}
