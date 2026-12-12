package com.ridemitra.backend.dto;

import java.util.List;

/**
 * Single ranked ride match result with straight-line geographical proximity metrics,
 * score breakdown, Phase 5.11 optimistic-lock version, and human-readable explanations.
 */
public record RideMatchItemResponse(
        PassengerRideSearchResponse ride,
        Long rideVersion,
        double matchScore,
        MatchQuality matchQuality,
        String qualityLabel,
        Double destinationDistanceKm,
        Double pickupDistanceKm,
        long departureDeltaMinutes,
        List<String> matchReasons,
        RideMatchScoreBreakdown scoreBreakdown
) {
    public RideMatchItemResponse(
            PassengerRideSearchResponse ride,
            Long rideVersion,
            double matchScore,
            MatchQuality matchQuality,
            Double destinationDistanceKm,
            Double pickupDistanceKm,
            long departureDeltaMinutes,
            List<String> matchReasons,
            RideMatchScoreBreakdown scoreBreakdown
    ) {
        this(
                ride,
                rideVersion,
                matchScore,
                matchQuality,
                defaultQualityLabel(matchQuality, matchScore),
                destinationDistanceKm,
                pickupDistanceKm,
                departureDeltaMinutes,
                matchReasons,
                scoreBreakdown
        );
    }

    public static String defaultQualityLabel(MatchQuality quality, double score) {
        if (quality == MatchQuality.ALTERNATIVE) {
            return "Fair (Relaxed Preference)";
        }
        if (score >= 80.0 || quality == MatchQuality.EXACT) {
            return "Excellent";
        }
        if (score >= 60.0 || quality == MatchQuality.HIGH) {
            return "Good";
        }
        return "Fair";
    }
}
