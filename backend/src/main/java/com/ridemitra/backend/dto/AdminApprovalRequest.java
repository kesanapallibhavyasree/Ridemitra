package com.ridemitra.backend.dto;

import jakarta.validation.constraints.Size;

/**
 * Optional request payload for Admin actions supporting optional remarks (e.g., driver approval or activation/deactivation).
 */
public record AdminApprovalRequest(
        @Size(max = 255, message = "Verification remarks must not exceed 255 characters.")
        String remarks
) {}
