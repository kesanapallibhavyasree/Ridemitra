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
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Deterministic 100-point rule-based airport carpool scorer and ranker:
 * - Destination compatibility: 30
 * - Departure time compatibility: 25
 * - Airport & terminal compatibility: 10
 * - Available seat compatibility: 10
 * - Luggage compatibility: 10
 * - Fare competitiveness: 10
 * - Driver rating: 5
 * Total: 100 points.
 */
@Component
public class RideMatchingScorer {

    private static final Pattern PUNCTUATION_PATTERN = Pattern.compile("[^a-z0-9\\s]");
    private static final Pattern TERMINAL_NUMBER_PATTERN = Pattern.compile("(?:terminal|\\bt)\\s*([0-9]+[a-z]?)");

    private static final Map<String, String> PHRASE_ALIASES = buildPhraseAliases();

    private static final Set<String> GENERIC_STOP_TOKENS = Set.of(
            "city", "phase", "sector", "road", "block", "part", "near", "area",
            "tech", "park", "hub", "corridor", "expressway", "highway",
            "metro", "station", "international", "airport", "terminal",
            "east", "west", "north", "south", "central", "main", "new", "old",
            "delhi", "bengaluru", "bangalore", "gurugram", "gurgaon", "mumbai",
            "hyderabad", "chennai", "kolkata", "pune", "ahmedabad", "kochi", "goa",
            "haryana", "karnataka", "maharashtra", "telangana", "tamil", "nadu",
            "bengal", "uttar", "pradesh", "ncr"
    );

    public static final Comparator<RideMatchItemResponse> RANKING_COMPARATOR = Comparator
            .comparingDouble(RideMatchItemResponse::matchScore).reversed()
            .thenComparingLong(item -> Math.abs(item.departureDeltaMinutes()))
            .thenComparing(
                    Comparator.comparingDouble((RideMatchItemResponse item) ->
                            item.scoreBreakdown() != null ? item.scoreBreakdown().destinationScore() : 0.0
                    ).reversed()
            )
            .thenComparing(
                    RideMatchItemResponse::destinationDistanceKm,
                    Comparator.nullsLast(Double::compareTo)
            )
            .thenComparing(item -> item.ride().farePerPassenger())
            .thenComparing(
                    item -> item.ride().driverAverageRating(),
                    Comparator.nullsLast(Comparator.reverseOrder())
            )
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
        double pickupScore = scoreAirportAndTerminal(ride, request, pickupDistanceKm, reasons);
        double seatScore = scoreSeatCompatibility(ride, request, reasons);
        double luggageScore = scoreLuggageCompatibility(ride, request, reasons);
        double fareScore = scoreFare(ride.getFarePerPassenger(), minCandidateFare, maxCandidateFare, reasons);
        double driverRatingScore = scoreDriverRating(ride, reasons);

        if (extraNotes != null) {
            reasons.addAll(extraNotes);
        }

        double total = clampScore(
                destinationScore + timeScore + pickupScore + seatScore + luggageScore + fareScore + driverRatingScore
        );

        MatchQuality quality = isAlternative ? MatchQuality.ALTERNATIVE : classifyQuality(total);
        String qualityLabel = classifyQualityLabel(total, isAlternative);

        RideMatchScoreBreakdown breakdown = new RideMatchScoreBreakdown(
                round2(destinationScore),
                round2(timeScore),
                round2(pickupScore),
                round2(fareScore),
                round2(seatScore + luggageScore),
                round2(driverRatingScore),
                round2(seatScore),
                round2(luggageScore),
                round2(driverRatingScore)
        );

        return new RideMatchItemResponse(
                PassengerRideSearchResponse.from(ride),
                ride.getVersion(),
                round2(total),
                quality,
                qualityLabel,
                destinationDistanceKm,
                pickupDistanceKm,
                departureDeltaMinutes,
                List.copyOf(reasons),
                breakdown
        );
    }

    public TextMatchLevel evaluateDestinationTextSimilarity(Ride ride, RideMatchRequest request) {
        String reqDest = normalizeDestinationPhrase(request.destinationName());
        String reqLocality = normalizeDestinationPhrase(request.destinationLocality());
        String rideDest = normalizeDestinationPhrase(ride.getDestinationName());
        String rideLocality = normalizeDestinationPhrase(ride.getDestinationLocality());

        String reqDestCompact = reqDest.replace(" ", "");
        String rideDestCompact = rideDest.replace(" ", "");

        if (!reqDest.isEmpty() && (rideDest.equals(reqDest) || rideDestCompact.equals(reqDestCompact))) {
            return TextMatchLevel.EXACT_DESTINATION;
        }

        String reqCore = stripGenericStopsCompact(reqDest);
        String rideCore = stripGenericStopsCompact(rideDest);
        if (!reqCore.isEmpty() && reqCore.equals(rideCore)) {
            return TextMatchLevel.EXACT_DESTINATION;
        }

        if (!reqDest.isEmpty() && (rideDest.contains(reqDest) || reqDest.contains(rideDest))) {
            return TextMatchLevel.LOCALITY_OR_SUBSTRING;
        }
        if (!reqCore.isEmpty() && !rideCore.isEmpty() && (rideCore.contains(reqCore) || reqCore.contains(rideCore))) {
            return TextMatchLevel.LOCALITY_OR_SUBSTRING;
        }

        String reqAreaCompact = stripGenericStopsCompact(reqLocality);
        String rideAreaCompact = stripGenericStopsCompact(rideLocality);
        if (!reqLocality.isEmpty() && !rideLocality.isEmpty()) {
            if (rideLocality.equals(reqLocality)
                    || (!reqAreaCompact.isEmpty() && reqAreaCompact.equals(rideAreaCompact))) {
                return TextMatchLevel.LOCALITY_OR_SUBSTRING;
            }
            if ((!reqCore.isEmpty() && rideLocality.contains(reqCore))
                    || (!rideCore.isEmpty() && reqLocality.contains(rideCore))) {
                return TextMatchLevel.LOCALITY_OR_SUBSTRING;
            }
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
                reasons.add(String.format("Destination proximity %.2f km (exact area)", destinationDistanceKm));
                return 30.0;
            }
            double denominator = Math.max(0.5, maxDistanceKm - 0.5);
            double ratio = Math.max(0.0, 1.0 - ((destinationDistanceKm - 0.5) / denominator));
            reasons.add(String.format("Destination proximity %.2f km", destinationDistanceKm));
            return 30.0 * ratio;
        }

        TextMatchLevel level = evaluateDestinationTextSimilarity(ride, request);
        return switch (level) {
            case EXACT_DESTINATION -> {
                reasons.add("Exact destination/locality match");
                yield 30.0;
            }
            case LOCALITY_OR_SUBSTRING -> {
                reasons.add("Compatible locality area match");
                yield 23.0;
            }
            case TOKEN_OVERLAP -> {
                reasons.add("Nearby locality keyword match");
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

    private double scoreAirportAndTerminal(
            Ride ride,
            RideMatchRequest request,
            Double pickupDistanceKm,
            List<String> reasons
    ) {
        if (pickupDistanceKm != null) {
            double score = pickupDistanceKm <= 0.2
                    ? 10.0
                    : 10.0 * Math.max(0.0, 1.0 - ((pickupDistanceKm - 0.2) / 1.8));
            reasons.add(String.format("Airport pickup proximity %.2f km", pickupDistanceKm));
            return score;
        }

        double score = 3.0; // Verified source airport match
        String prefTerminal = normalizeTerminal(request.preferredTerminal());
        String rideTerminal = normalizeTerminal(ride.getPickupTerminal());
        if (prefTerminal.isEmpty()) {
            score += 4.0;
            reasons.add("Departs from " + ride.getSourceAirportCode() + " (" + ride.getPickupTerminal() + ")");
        } else if (terminalsCompatible(prefTerminal, rideTerminal)) {
            score += 5.0;
            reasons.add("Matching airport terminal (" + ride.getPickupTerminal() + ")");
        }

        String prefPillar = normalizePlain(request.preferredPillar());
        String ridePillar = normalizePlain(ride.getPickupPillar());
        if (prefPillar.isEmpty() || (!ridePillar.isEmpty() && (ridePillar.contains(prefPillar) || prefPillar.contains(ridePillar)))) {
            score += 2.0;
            if (!prefPillar.isEmpty() && !ridePillar.isEmpty()) {
                reasons.add("Matching pickup pillar (" + ride.getPickupPillar() + ")");
            }
        }
        return Math.min(10.0, score);
    }

    private double scoreSeatCompatibility(Ride ride, RideMatchRequest request, List<String> reasons) {
        RideOptionType mode = request.rideOptionType() != null
                ? request.rideOptionType()
                : RideOptionType.SHARED_POOL;

        if (mode == RideOptionType.SOLO_RIDE) {
            reasons.add("Dedicated unshared cab available for SOLO_RIDE");
            return 10.0;
        }

        int extraSeats = Math.max(0, ride.getAvailableSeats() - request.requestedSeats());
        double seatScore = extraSeats >= 1 ? 10.0 : 8.0;
        reasons.add(String.format(
                "Fits %d requested seat(s) (%d/%d available)",
                request.requestedSeats(),
                ride.getAvailableSeats(),
                ride.getTotalOfferedSeats()
        ));
        return seatScore;
    }

    private double scoreLuggageCompatibility(Ride ride, RideMatchRequest request, List<String> reasons) {
        int extraLuggage = Math.max(0, ride.getAvailableLuggageBags() - request.requiredLuggageBags());
        double luggageScore = Math.min(10.0, 7.0 + (extraLuggage * 1.5));
        if (request.requiredLuggageBags() > 0) {
            reasons.add(String.format(
                    "Accommodates %d bag(s) (%d luggage slot(s) free)",
                    request.requiredLuggageBags(),
                    ride.getAvailableLuggageBags()
            ));
        }
        return luggageScore;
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
            reasons.add("Most competitive fare among matched rides");
        }
        return score;
    }

    private double scoreDriverRating(Ride ride, List<String> reasons) {
        BigDecimal avgRating = ride.getDriverProfile().getAverageRating();
        double ratingScore = avgRating != null
                ? Math.max(0.0, Math.min(5.0, avgRating.doubleValue()))
                : 3.5;
        if (avgRating != null && avgRating.doubleValue() >= 4.5) {
            reasons.add(String.format("Highly rated verified driver (%.1f★)", avgRating.doubleValue()));
        }
        return ratingScore;
    }

    private MatchQuality classifyQuality(double score) {
        if (score >= 80.0) {
            return MatchQuality.EXACT;
        }
        if (score >= 70.0) {
            return MatchQuality.HIGH;
        }
        return MatchQuality.GOOD;
    }

    private String classifyQualityLabel(double score, boolean isAlternative) {
        if (isAlternative) {
            return score >= 60.0 ? "Good (Relaxed Window)" : "Fair";
        }
        if (score >= 80.0) {
            return "Excellent";
        }
        if (score >= 60.0) {
            return "Good";
        }
        return "Fair";
    }

    private double clampScore(double rawScore) {
        return Math.max(0.0, Math.min(100.0, rawScore));
    }

    private double round2(double value) {
        return Math.round(value * 100.0) / 100.0;
    }

    static String normalizeDestinationPhrase(String value) {
        if (value == null || value.isBlank()) {
            return "";
        }
        String cleaned = PUNCTUATION_PATTERN.matcher(value.trim().toLowerCase(Locale.ROOT)).replaceAll(" ");
        cleaned = cleaned.replaceAll("\\s+", " ").trim();
        for (Map.Entry<String, String> entry : PHRASE_ALIASES.entrySet()) {
            cleaned = cleaned.replaceAll("\\b" + Pattern.quote(entry.getKey()) + "\\b", entry.getValue());
        }
        return cleaned.replaceAll("\\s+", " ").trim();
    }

    private static String stripGenericStopsCompact(String normalizedPhrase) {
        if (normalizedPhrase.isEmpty()) {
            return "";
        }
        return Arrays.stream(normalizedPhrase.split("\\s+"))
                .filter(tok -> !GENERIC_STOP_TOKENS.contains(tok))
                .collect(Collectors.joining());
    }

    private Set<String> extractSignificantTokens(String text) {
        return Arrays.stream(text.split("[^a-z0-9]+"))
                .filter(token -> token.length() >= 2 && !GENERIC_STOP_TOKENS.contains(token))
                .collect(Collectors.toSet());
    }

    private String normalizeTerminal(String terminal) {
        String plain = normalizePlain(terminal);
        Matcher m = TERMINAL_NUMBER_PATTERN.matcher(plain);
        if (m.find()) {
            return "terminal " + m.group(1);
        }
        return plain;
    }

    private boolean terminalsCompatible(String a, String b) {
        return a.equals(b) || a.contains(b) || b.contains(a);
    }

    private String normalizePlain(String value) {
        return value == null ? "" : PUNCTUATION_PATTERN.matcher(value.trim().toLowerCase(Locale.ROOT))
                .replaceAll(" ")
                .replaceAll("\\s+", " ")
                .trim();
    }

    private static Map<String, String> buildPhraseAliases() {
        Map<String, String> aliases = new LinkedHashMap<>();
        aliases.put("sec", "sector");
        aliases.put("ph", "phase");
        aliases.put("rd", "road");
        aliases.put("stn", "station");
        aliases.put("intl", "international");
        aliases.put("apt", "airport");
        aliases.put("expwy", "expressway");
        aliases.put("hwy", "highway");
        aliases.put("bangalore", "bengaluru");
        aliases.put("gurgaon", "gurugram");
        aliases.put("white field", "whitefield");
        aliases.put("itpl", "whitefield");
        aliases.put("bkc", "bandra kurla complex");
        aliases.put("cp", "connaught place");
        aliases.put("south ex", "south extension");
        aliases.put("e city", "electronic city");
        aliases.put("ecity", "electronic city");
        aliases.put("hi tech", "hitec");
        aliases.put("hitech", "hitec");
        aliases.put("cybercity", "cyber city");
        aliases.put("tnagar", "t nagar");
        aliases.put("bidhannagar", "salt lake");
        return Map.copyOf(aliases);
    }

    public enum TextMatchLevel {
        EXACT_DESTINATION,
        LOCALITY_OR_SUBSTRING,
        TOKEN_OVERLAP,
        UNRELATED
    }
}
