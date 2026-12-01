package com.ridemitra.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/**
 * Request DTO for submitting or updating a driver's driving licence details.
 */
public record DriverLicenseRequest(
        @NotBlank(message = "Driving license number is required.")
        @Size(min = 5, max = 50, message = "Driving license number must be between 5 and 50 characters.")
        String licenseNumber,

        @NotBlank(message = "Driving license category is required.")
        @Size(min = 2, max = 60, message = "Driving license category must be between 2 and 60 characters.")
        String licenseCategory,

        @PastOrPresent(message = "Driving license issue date cannot be in the future.")
        LocalDate licenseIssueDate,

        @NotNull(message = "Driving license expiry date is required.")
        LocalDate licenseExpiryDate,

        @Size(max = 500, message = "Driving license front document URL must not exceed 500 characters.")
        String licenseFrontDocumentUrl,

        @Size(max = 500, message = "Driving license back document URL must not exceed 500 characters.")
        String licenseBackDocumentUrl
) {}
