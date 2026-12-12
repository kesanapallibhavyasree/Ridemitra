package com.ridemitra.backend.dto;

import jakarta.validation.constraints.Size;

/**
 * Optional rejection reason payload when a driver declines an available passenger ride request.
 */
public record RejectRideRequestPayload(
        @Size(max = 255, message = "Rejection reason must not exceed 255 characters.")
        String reason
) {}
