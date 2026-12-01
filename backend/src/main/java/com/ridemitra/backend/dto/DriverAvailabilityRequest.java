package com.ridemitra.backend.dto;

import jakarta.validation.constraints.NotNull;

/**
 * Request DTO for toggling driver dispatch availability (online/offline).
 */
public record DriverAvailabilityRequest(
        @NotNull(message = "Availability status is required.")
        Boolean available
) {}
