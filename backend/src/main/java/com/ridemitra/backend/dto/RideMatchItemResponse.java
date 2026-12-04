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
        Double destinationDistanceKm,
        Double pickupDistanceKm,
        long departureDeltaMinutes,
        List<String> matchReasons,
        RideMatchScoreBreakdown scoreBreakdown
) {}
