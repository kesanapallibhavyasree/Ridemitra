package com.ridemitra.backend.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Request payload for toggling a passenger's verified identity flag.
 */
public record PassengerIdentityVerificationRequest(
        @NotNull(message = "Verified flag is required.")
        Boolean verified,

        @Size(max = 255, message = "Remarks must not exceed 255 characters.")
        String remarks
) {}
