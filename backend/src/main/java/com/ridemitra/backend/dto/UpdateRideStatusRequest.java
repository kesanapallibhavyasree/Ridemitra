package com.ridemitra.backend.dto;

import com.ridemitra.backend.entity.enums.RideStatus;
import jakarta.validation.constraints.NotNull;

/**
 * Request payload for transitioning an active ride's operational status
 * (e.g., SCHEDULED/FULL -> IN_PROGRESS -> COMPLETED).
 */
public record UpdateRideStatusRequest(
        @NotNull(message = "Target ride status is required.")
        RideStatus status
) {}
