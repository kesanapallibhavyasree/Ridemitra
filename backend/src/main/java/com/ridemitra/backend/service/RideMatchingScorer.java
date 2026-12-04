package com.ridemitra.backend.service;

import com.ridemitra.backend.dto.MatchQuality;
import com.ridemitra.backend.dto.PassengerRideSearchResponse;
import com.ridemitra.backend.dto.RideMatchItemResponse;
import com.ridemitra.backend.dto.RideMatchRequest;
import com.ridemitra.backend.dto.RideMatchScoreBreakdown;
import com.ridemitra.backend.entity.Ride;
import com.ridemitra.backend.entity.enums.RideOptionType;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Deterministic 100-point rule-based scorer and ranker for passenger ride matching.
 * Clamps all scores to [0.0, 100.0] and applies consistent tie-breaking.
 */
@Component
public class RideMatchingScorer {

    public static final Comparator<RideMatchItemResponse> RANKING_COMPARATOR = Comparator
            .comparingDouble(RideMatchItemResponse::matchScore).reversed()
            .thenComparing(
                    RideMatchItemResponse::destinationDistanceKm,
                    Comparator.nullsLast(Double::compareTo)
            )
            .thenComparingLong(item -> Math.abs(item.departureDeltaMinutes()))
            .thenComparing(item -> item.ride().farePerPassenger())
            .thenComparing(item -> item.ride().departureTime())
            .thenComparing(item -> item.ride().rideId(), Comparator.nullsLast(Long::compareTo));

    public RideMatchItemResponse scoreCandidate(
            Ride ride,
            RideMatchRequest request,
            Double destinationDistanceKm,
            Double pickupDistanceKm,
            double maxDistanceKm,
            int maxEarlyMinutes,
            int maxWaitingMinutes,
            BigDecimal minCandidateFare,
            BigDecimal maxCandidateFare,
            boolean isAlternative,
            List<String> extraNotes
    ) {
        List<String> reasons = new ArrayList<>();

        double destinationScore = scoreDestination(ride, request, destinationDistanceKm, maxDistanceKm, reasons);
        long departureDeltaMinutes = ChronoUnit.MINUTES.between(request.preferredDepartureTime(), ride.getDepartureTime());
        double timeScore = scoreDepartureTime(departureDeltaMinutes, maxEarlyMinutes, maxWaitingMinutes, reasons);
        double pickupScore = scorePickup(ride, request, pickupDistanceKm, reasons);
        double fareScore = scoreFare(ride.getFarePerPassenger(), minCandidateFare, maxCandidateFare, reasons);
        double capacityScore = scoreCapacity(ride, request, reasons);
        double preferenceScore = scorePreferenceAndRating(ride, request, reasons);

        if (extraNotes != null) {
            reasons.addAll(extraNotes);
        }

        double total = clampScore(
                destinationScore + timeScore + pickupScore + fareScore + capacityScore + preferenceScore
        );

        MatchQuality quality = isAlternative ? MatchQuality.ALTERNATIVE : classifyQuality(total);

        RideMatchScoreBreakdown breakdown = new RideMatchScoreBreakdown(
                round2(destinationScore),
                round2(timeScore),
                round2(pickupScore),
                round2(fareScore),
                round2(capacityScore),
                round2(preferenceScore)
        );

        return new RideMatchItemResponse(
                PassengerRideSearchResponse.from(ride),
                ride.getVersion(),
                round2(total),
                quality,
                destinationDistanceKm,
                pickupDistanceKm,
                departureDeltaMinutes,
                List.copyOf(reasons),
                breakdown
        );
    }

    public TextMatchLevel evaluateDestinationTextSimilarity(Ride ride, RideMatchRequest request) {
        String reqDest = normalize(request.destinationName());
        String reqLocality = normalize(request.destinationLocality());
        String rideDest = normalize(ride.getDestinationName());
        String rideLocality = normalize(ride.getDestinationLocality());

        if (!reqDest.isEmpty() && rideDest.equals(reqDest)) {
            return TextMatchLevel.EXACT_DESTINATION;
        }
        if (!reqDest.isEmpty() && (rideDest.contains(reqDest) || reqDest.contains(rideDest))) {
            return TextMatchLevel.LOCALITY_OR_SUBSTRING;
        }
        if (!reqLocality.isEmpty() && (rideLocality.equals(reqLocality)
                || rideLocality.contains(reqLocality)
                || reqLocality.contains(rideLocality))) {
            return TextMatchLevel.LOCALITY_OR_SUBSTRING;
        }

        Set<String> reqTokens = extractSignificantTokens(reqDest + " " + reqLocality);
        Set<String> rideTokens = extractSignificantTokens(rideDest + " " + rideLocality);
        long overlap = reqTokens.stream().filter(rideTokens::contains).count();
        if (overlap >= 1) {
            return TextMatchLevel.TOKEN_OVERLAP;
        }
        return TextMatchLevel.UNRELATED;
    }

    private double scoreDestination(
            Ride ride,
            RideMatchRequest request,
            Double destinationDistanceKm,
            double maxDistanceKm,
            List<String> reasons
    ) {
        if (destinationDistanceKm != null) {
            if (destinationDistanceKm <= 0.5) {
                reasons.add(String.format("Destination straight-line proximity %.2f km (exact area)", destinationDistanceKm));
                return 35.0;
            }
            double denominator = Math.max(0.5, maxDistanceKm - 0.5);
            double ratio = Math.max(0.0, 1.0 - ((destinationDistanceKm - 0.5) / denominator));
            reasons.add(String.format("Destination straight-line proximity %.2f km", destinationDistanceKm));
            return 35.0 * ratio;
        }

        TextMatchLevel level = evaluateDestinationTextSimilarity(ride, request);
        return switch (level) {
            case EXACT_DESTINATION -> {
                reasons.add("Exact destination name match");
                yield 35.0;
            }
            case LOCALITY_OR_SUBSTRING -> {
                reasons.add("Matching destination area/locality");
                yield 24.0;
            }
            case TOKEN_OVERLAP -> {
                reasons.add("Partial destination keyword match");
                yield 15.0;
            }
            case UNRELATED -> 0.0;
        };
    }

    private double scoreDepartureTime(
            long departureDeltaMinutes,
            int maxEarlyMinutes,
            int maxWaitingMinutes,
            List<String> reasons
    ) {
        long absDelta = Math.abs(departureDeltaMinutes);
        long windowBound = departureDeltaMinutes >= 0
                ? Math.max(1, maxWaitingMinutes)
                : Math.max(1, maxEarlyMinutes);

        if (absDelta == 0) {
            reasons.add("Exact departure time match");
            return 25.0;
        }
        double ratio = Math.max(0.0, 1.0 - ((double) absDelta / windowBound));
        if (departureDeltaMinutes > 0) {
            reasons.add(String.format("Departs %d min after preferred time", absDelta));
        } else {
            reasons.add(String.format("Departs %d min before preferred time", absDelta));
        }
        return 25.0 * ratio;
    }

    private double scorePickup(
            Ride ride,
            RideMatchRequest request,
            Double pickupDistanceKm,
            List<String> reasons
    ) {
        if (pickupDistanceKm != null) {
            double score = pickupDistanceKm <= 0.2
                    ? 10.0
                    : 10.0 * Math.max(0.0, 1.0 - ((pickupDistanceKm - 0.2) / 1.8));
            reasons.add(String.format("Approximate straight-line pickup proximity %.2f km", pickupDistanceKm));
            return score;
        }

        double score = 0.0;
        String prefTerminal = normalize(request.preferredTerminal());
        String rideTerminal = normalize(ride.getPickupTerminal());
        if (!prefTerminal.isEmpty() && rideTerminal.equals(prefTerminal)) {
            score += 6.0;
            reasons.add("Same pickup terminal (" + ride.getPickupTerminal() + ")");
        }

        String prefPillar = normalize(request.preferredPillar());
        String ridePillar = normalize(ride.getPickupPillar());
        if (!prefPillar.isEmpty() && !ridePillar.isEmpty() && ridePillar.equals(prefPillar)) {
            score += 4.0;
            reasons.add("Same pickup pillar (" + ride.getPickupPillar() + ")");
        }
        return score;
    }

    private double scoreFare(
            BigDecimal fare,
            BigDecimal minFare,
            BigDecimal maxFare,
            List<String> reasons
    ) {
        if (minFare == null || maxFare == null || maxFare.compareTo(minFare) <= 0) {
            return 10.0;
        }
        double range = maxFare.subtract(minFare).doubleValue();
        double diffFromMax = maxFare.subtract(fare).doubleValue();
        double score = 10.0 * Math.max(0.0, Math.min(1.0, diffFromMax / range));
        if (fare.compareTo(minFare) == 0) {
            reasons.add("Lowest fare among matched rides");
        }
        return score;
    }

    private double scoreCapacity(Ride ride, RideMatchRequest request, List<String> reasons) {
        RideOptionType mode = request.rideOptionType() != null
                ? request.rideOptionType()
                : RideOptionType.SHARED_POOL;

        if (mode == RideOptionType.SOLO_RIDE) {
            reasons.add("Unshared ride eligible for SOLO_RIDE");
            return 10.0;
        }

        int extraLuggage = Math.max(0, ride.getAvailableLuggageBags() - request.requiredLuggageBags());
        double luggageBonus = Math.min(5.0, 3.0 + extraLuggage);
        reasons.add(String.format(
                "Fits %d seat(s) and %d bag(s) (%d seat(s) available)",
                request.requestedSeats(),
                request.requiredLuggageBags(),
                ride.getAvailableSeats()
        ));
        return 5.0 + luggageBonus;
    }

    private double scorePreferenceAndRating(Ride ride, RideMatchRequest request, List<String> reasons) {
        double vehicleScore;
        if (request.preferredVehicleCategory() == null) {
            vehicleScore = 2.5;
        } else if (ride.getVehicle().getVehicleCategory() == request.preferredVehicleCategory()) {
            vehicleScore = 5.0;
            reasons.add("Matches preferred vehicle category (" + request.preferredVehicleCategory() + ")");
        } else {
            vehicleScore = 0.0;
        }

        BigDecimal avgRating = ride.getDriverProfile().getAverageRating();
        double ratingScore = avgRating != null
                ? Math.max(0.0, Math.min(5.0, avgRating.doubleValue()))
                : 2.5;
        return vehicleScore + ratingScore;
    }

    private MatchQuality classifyQuality(double score) {
        if (score >= 85.0) {
            return MatchQuality.EXACT;
        }
        if (score >= 70.0) {
            return MatchQuality.HIGH;
        }
        return MatchQuality.GOOD;
    }

    private double clampScore(double rawScore) {
        return Math.max(0.0, Math.min(100.0, rawScore));
    }

    private double round2(double value) {
        return Math.round(value * 100.0) / 100.0;
    }

    private String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }

    private Set<String> extractSignificantTokens(String text) {
        return Arrays.stream(text.split("[^a-z0-9]+"))
                .filter(token -> token.length() >= 3)
                .collect(Collectors.toSet());
    }

    public enum TextMatchLevel {
        EXACT_DESTINATION,
        LOCALITY_OR_SUBSTRING,
        TOKEN_OVERLAP,
        UNRELATED
    }
}
