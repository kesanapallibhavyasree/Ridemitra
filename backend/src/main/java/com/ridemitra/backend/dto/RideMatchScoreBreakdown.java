package com.ridemitra.backend.dto;

/**
 * Transparent breakdown of the 100-point rule-based ride matching score.
 */
public record RideMatchScoreBreakdown(
        double destinationScore,
        double timeScore,
        double pickupScore,
        double fareScore,
        double capacityScore,
        double preferenceAndRatingScore
) {}
