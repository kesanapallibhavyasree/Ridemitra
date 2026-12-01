package com.ridemitra.backend.dto;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Request DTO for updating permitted passenger profile fields.
 * Security-sensitive fields (email, password, role, account status, userId, identityVerified)
 * are intentionally excluded and cannot be modified via this DTO.
 */
public record UpdatePassengerProfileRequest(
        @Size(min = 2, max = 100, message = "Full name must be between 2 and 100 characters.")
        @Pattern(regexp = ".*\\S.*", message = "Full name must not be blank.")
        String fullName,

        @Pattern(
                regexp = "^\\+?[1-9]\\d{7,14}$",
                message = "Phone number must contain 8 to 15 digits with an optional leading '+'."
        )
        String phoneNumber,

        @Size(min = 2, max = 10, message = "Preferred airport code must be between 2 and 10 characters.")
        @Pattern(
                regexp = "^[A-Za-z0-9]{2,10}$",
                message = "Preferred airport code must contain 2 to 10 alphanumeric characters."
        )
        String preferredAirportCode,

        @Size(min = 2, max = 100, message = "Emergency contact name must be between 2 and 100 characters.")
        @Pattern(regexp = ".*\\S.*", message = "Emergency contact name must not be blank.")
        String emergencyContactName,

        @Pattern(
                regexp = "^\\+?[1-9]\\d{7,14}$",
                message = "Emergency contact phone must contain 8 to 15 digits with an optional leading '+'."
        )
        String emergencyContactPhone
) {}
