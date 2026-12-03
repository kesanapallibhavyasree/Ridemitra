package com.ridemitra.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Request payload requiring clear justification remarks for rejection, suspension, or account blocking.
 */
public record AdminReasonRequest(
        @NotBlank(message = "Reason is required.")
        @Size(min = 10, max = 255, message = "Reason must be between 10 and 255 characters.")
        String reason
) {}
