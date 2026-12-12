package com.ridemitra.backend.dto;

/**
 * Transparent breakdown of the 100-point rule-based ride matching score:
 * destination (30) + departure time (25) + airport & terminal (10) +
 * available seats (10) + luggage (10) + fare competitiveness (10) + driver rating (5) = 100.
 */
public record RideMatchScoreBreakdown(
        double destinationScore,
        double timeScore,
        double pickupScore,
        double fareScore,
        double capacityScore,
        double preferenceAndRatingScore,
        double seatScore,
        double luggageScore,
        double driverRatingScore
) {
    public RideMatchScoreBreakdown(
            double destinationScore,
            double timeScore,
            double pickupScore,
            double fareScore,
            double capacityScore,
            double preferenceAndRatingScore
    ) {
        this(
                destinationScore,
                timeScore,
                pickupScore,
                fareScore,
                capacityScore,
                preferenceAndRatingScore,
                capacityScore / 2.0,
                capacityScore / 2.0,
                preferenceAndRatingScore
        );
    }
}
