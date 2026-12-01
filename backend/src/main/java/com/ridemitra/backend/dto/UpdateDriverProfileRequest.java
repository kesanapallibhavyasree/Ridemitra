package com.ridemitra.backend.dto;

import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/**
 * Request DTO for updating permitted driver personal/profile fields.
 * Security-sensitive fields (email, password, role, accountStatus, verificationStatus, verifiedAt, userId)
 * are intentionally excluded and cannot be altered by drivers.
 */
public record UpdateDriverProfileRequest(
        @Size(min = 2, max = 100, message = "Full name must be between 2 and 100 characters.")
        @Pattern(regexp = ".*\\S.*", message = "Full name must not be blank.")
        String fullName,

        @Pattern(
                regexp = "^\\+?[1-9]\\d{7,14}$",
                message = "Phone number must contain 8 to 15 digits with an optional leading '+'."
        )
        String phoneNumber,

        @Past(message = "Date of birth must be in the past.")
        LocalDate dateOfBirth,

        @Size(min = 5, max = 255, message = "Residential address must be between 5 and 255 characters.")
        @Pattern(regexp = ".*\\S.*", message = "Residential address must not be blank.")
        String residentialAddress,

        @Size(min = 2, max = 100, message = "Emergency contact name must be between 2 and 100 characters.")
        @Pattern(regexp = ".*\\S.*", message = "Emergency contact name must not be blank.")
        String emergencyContactName,

        @Pattern(
                regexp = "^\\+?[1-9]\\d{7,14}$",
                message = "Emergency contact phone must contain 8 to 15 digits with an optional leading '+'."
        )
        String emergencyContactPhone,

        @Pattern(
                regexp = "^[A-Za-z]{5}[0-9]{4}[A-Za-z]{1}$",
                message = "PAN number must follow standard format (e.g. ABCDE1234F)."
        )
        String panNumber
) {}
