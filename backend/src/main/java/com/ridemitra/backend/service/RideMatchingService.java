package com.ridemitra.backend.service;

import com.ridemitra.backend.dto.RideMatchItemResponse;
import com.ridemitra.backend.dto.RideMatchRequest;
import com.ridemitra.backend.dto.RideMatchResponse;
import com.ridemitra.backend.entity.DriverProfile;
import com.ridemitra.backend.entity.Ride;
import com.ridemitra.backend.entity.User;
import com.ridemitra.backend.entity.Vehicle;
import com.ridemitra.backend.entity.enums.DriverVerificationStatus;
import com.ridemitra.backend.entity.enums.RideOptionType;
import com.ridemitra.backend.entity.enums.RideStatus;
import com.ridemitra.backend.entity.enums.UserRole;
import com.ridemitra.backend.entity.enums.UserStatus;
import com.ridemitra.backend.exception.InvalidRequestException;
import com.ridemitra.backend.exception.ResourceNotFoundException;
import com.ridemitra.backend.repository.BookingRepository;
import com.ridemitra.backend.repository.RideRepository;
import com.ridemitra.backend.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Read-only passenger ride matching engine.
 * Evaluates actual scheduled airport rides against:
 * 1) Strict 12-point hard eligibility rules (driver status/verification/docs, airport, future departure,
 *    SCHEDULED status, unreserved N-1 seat capacity, luggage, solo/shared category, valid DB entities),
 * 2) Geographical proximity or normalized locality/alias equivalence,
 * 3) Asia/Kolkata consistent time-window matching without silent expansion,
 * 4) Deterministic 100-point scoring & ranking, plus internal matching diagnostics.
 */
@Service
public class RideMatchingService {

    private static final Logger log = LoggerFactory.getLogger(RideMatchingService.class);

    public static final ZoneId AIRPORT_TIME_ZONE = ZoneId.of("Asia/Kolkata");
    private static final int DEFAULT_MAX_EARLY_MINUTES = 15;
    private static final int DEFAULT_MAX_WAITING_MINUTES = 45; // 60m default total window
    private static final double DEFAULT_MAX_DISTANCE_KM = 10.0;
    private static final int DEFAULT_LIMIT = 10;
    private static final int ALTERNATIVE_TIME_EXTENSION_MINUTES = 30;
    private static final int MAX_RELAXED_WINDOW_MINUTES = 120;
    private static final double ALTERNATIVE_DISTANCE_EXTENSION_KM = 5.0;
    private static final double ALTERNATIVE_MAX_DISTANCE_CAP_KM = 25.0;

    private final UserRepository userRepository;
    private final RideRepository rideRepository;
    private final RouteProximityEstimator routeProximityEstimator;
    private final RideMatchingScorer rideMatchingScorer;
    private final DriverVerificationService driverVerificationService;
    private final BookingRepository bookingRepository;

    public RideMatchingService(
            UserRepository userRepository,
            RideRepository rideRepository,
            RouteProximityEstimator routeProximityEstimator,
            RideMatchingScorer rideMatchingScorer,
            DriverVerificationService driverVerificationService
    ) {
        this(
                userRepository,
                rideRepository,
                routeProximityEstimator,
                rideMatchingScorer,
                driverVerificationService,
                null
        );
    }

    @Autowired
    public RideMatchingService(
            UserRepository userRepository,
            RideRepository rideRepository,
            RouteProximityEstimator routeProximityEstimator,
            RideMatchingScorer rideMatchingScorer,
            DriverVerificationService driverVerificationService,
            BookingRepository bookingRepository
    ) {
        this.userRepository = userRepository;
        this.rideRepository = rideRepository;
        this.routeProximityEstimator = routeProximityEstimator;
        this.rideMatchingScorer = rideMatchingScorer;
        this.driverVerificationService = driverVerificationService;
        this.bookingRepository = bookingRepository;
    }

    @Transactional(readOnly = true)
    public RideMatchResponse findMatches(String authenticatedEmail, RideMatchRequest request) {
        return evaluateMatchesInternal(authenticatedEmail, request).response();
    }

    /**
     * Internal/development execution returning both sanitized passenger response and
     * aggregate matching diagnostics (never exposed to ordinary passengers).
     */
    @Transactional(readOnly = true)
    public MatchEvaluationResult evaluateMatchesWithDiagnostics(String authenticatedEmail, RideMatchRequest request) {
        return evaluateMatchesInternal(authenticatedEmail, request);
    }

    private MatchEvaluationResult evaluateMatchesInternal(String authenticatedEmail, RideMatchRequest request) {
        resolveActivePassenger(authenticatedEmail);
        validateRequest(request);

        String airportCode = request.sourceAirportCode().trim().toUpperCase(Locale.ROOT);
        int maxEarlyMinutes = request.maxEarlyMinutes() != null ? request.maxEarlyMinutes() : DEFAULT_MAX_EARLY_MINUTES;
        int maxWaitingMinutes = request.maxWaitingMinutes() != null ? request.maxWaitingMinutes() : DEFAULT_MAX_WAITING_MINUTES;
        double maxDistanceKm = request.maxStraightLineDistanceKm() != null
                ? request.maxStraightLineDistanceKm()
                : DEFAULT_MAX_DISTANCE_KM;
        boolean includeAlternatives = request.includeAlternatives() == null || request.includeAlternatives();
        int limit = request.limit() != null ? request.limit() : DEFAULT_LIMIT;
        RideOptionType rideOptionType = request.rideOptionType() != null
                ? request.rideOptionType()
                : RideOptionType.SHARED_POOL;

        Instant now = Instant.now();
        Instant primaryEarliest = maxInstant(now, request.preferredDepartureTime().minus(maxEarlyMinutes, ChronoUnit.MINUTES));
        Instant primaryLatest = request.preferredDepartureTime().plus(maxWaitingMinutes, ChronoUnit.MINUTES);

        if (!primaryLatest.isAfter(now)) {
            throw new InvalidRequestException("Departure matching window must extend into the future.");
        }

        int altEarlyMinutes = Math.min(MAX_RELAXED_WINDOW_MINUTES, maxEarlyMinutes + ALTERNATIVE_TIME_EXTENSION_MINUTES);
        int altWaitingMinutes = Math.min(MAX_RELAXED_WINDOW_MINUTES, maxWaitingMinutes + ALTERNATIVE_TIME_EXTENSION_MINUTES);
        Instant queryEarliest = includeAlternatives
                ? maxInstant(now, request.preferredDepartureTime().minus(altEarlyMinutes, ChronoUnit.MINUTES))
                : primaryEarliest;
        Instant queryLatest = includeAlternatives
                ? request.preferredDepartureTime().plus(altWaitingMinutes, ChronoUnit.MINUTES)
                : primaryLatest;

        LocalDate today = LocalDate.now(AIRPORT_TIME_ZONE);

        // Gather all scheduled rides when persisted, plus legacy query candidates for compatibility
        List<Ride> allScheduled = safeList(rideRepository.findAllByStatusWithDetails(RideStatus.SCHEDULED));
        List<Ride> prefilteredCandidates = safeList(rideRepository.findMatchCandidates(
                RideStatus.SCHEDULED,
                airportCode,
                request.requestedSeats(),
                request.requiredLuggageBags(),
                queryEarliest,
                queryLatest,
                UserStatus.ACTIVE,
                DriverVerificationStatus.APPROVED,
                today
        ));

        Map<Long, Ride> combinedPoolMap = new LinkedHashMap<>();
        for (Ride r : allScheduled) {
            if (r != null && r.getId() != null) {
                combinedPoolMap.putIfAbsent(r.getId(), r);
            }
        }
        for (Ride r : prefilteredCandidates) {
            if (r != null && r.getId() != null) {
                combinedPoolMap.putIfAbsent(r.getId(), r);
            }
        }
        List<Ride> evaluationPool = new ArrayList<>(combinedPoolMap.values());

        DiagnosticCounters counters = new DiagnosticCounters();
        List<CandidateEvaluation> primaryCandidates = evaluateCandidates(
                evaluationPool,
                request,
                airportCode,
                rideOptionType,
                primaryEarliest,
                primaryLatest,
                maxDistanceKm,
                Boolean.TRUE.equals(request.strictVehicleCategory()),
                request.maxFarePerPassenger(),
                today,
                now,
                false,
                counters
        );

        if (!primaryCandidates.isEmpty()) {
            List<RideMatchItemResponse> rankedMatches = scoreAndRank(
                    primaryCandidates,
                    request,
                    maxDistanceKm,
                    maxEarlyMinutes,
                    maxWaitingMinutes,
                    limit
            );
            RideMatchDiagnostics diagnostics = counters.snapshot(evaluationPool.size(), rankedMatches.size());
            logDiagnostics(airportCode, rideOptionType, diagnostics);
            return new MatchEvaluationResult(
                    new RideMatchResponse(
                            rankedMatches.size(),
                            0,
                            rankedMatches,
                            List.of(),
                            String.format("Found %d matching ride(s) from %s.", rankedMatches.size(), airportCode),
                            List.of()
                    ),
                    diagnostics
            );
        }

        if (!includeAlternatives) {
            RideMatchDiagnostics diagnostics = counters.snapshot(evaluationPool.size(), 0);
            logDiagnostics(airportCode, rideOptionType, diagnostics);
            List<String> noMatchReasons = buildNoMatchReasons(diagnostics);
            return new MatchEvaluationResult(
                    new RideMatchResponse(
                            0,
                            0,
                            List.of(),
                            List.of(),
                            buildNoMatchSummary(airportCode, noMatchReasons),
                            noMatchReasons
                    ),
                    diagnostics
            );
        }

        DiagnosticCounters altCounters = new DiagnosticCounters();
        double altMaxDistanceKm = Math.min(ALTERNATIVE_MAX_DISTANCE_CAP_KM, maxDistanceKm + ALTERNATIVE_DISTANCE_EXTENSION_KM);
        List<CandidateEvaluation> alternativeCandidates = evaluateCandidates(
                evaluationPool,
                request,
                airportCode,
                rideOptionType,
                queryEarliest,
                queryLatest,
                altMaxDistanceKm,
                false, // Optional relaxed category while preserving all safety & capacity rules
                request.maxFarePerPassenger(),
                today,
                now,
                true,
                altCounters
        );

        List<RideMatchItemResponse> rankedAlternatives = scoreAndRank(
                alternativeCandidates,
                request,
                altMaxDistanceKm,
                altEarlyMinutes,
                altWaitingMinutes,
                limit
        );

        // If alternatives are empty, surface the primary/alternative diagnostic breakdown cleanly
        RideMatchDiagnostics diagnostics = (rankedAlternatives.isEmpty() ? counters : altCounters)
                .snapshot(evaluationPool.size(), rankedAlternatives.size());
        logDiagnostics(airportCode, rideOptionType, diagnostics);

        List<String> noMatchReasons = rankedAlternatives.isEmpty()
                ? buildNoMatchReasons(diagnostics)
                : List.of();
        String message = rankedAlternatives.isEmpty()
                ? buildNoMatchSummary(airportCode, noMatchReasons)
                : String.format(
                        "No exact matches found; returning %d eligible ride(s) within relaxed time or proximity preferences.",
                        rankedAlternatives.size()
                );

        return new MatchEvaluationResult(
                new RideMatchResponse(
                        0,
                        rankedAlternatives.size(),
                        List.of(),
                        rankedAlternatives,
                        message,
                        noMatchReasons
                ),
                diagnostics
        );
    }

    private List<CandidateEvaluation> evaluateCandidates(
            List<Ride> candidates,
            RideMatchRequest request,
            String targetAirportCode,
            RideOptionType rideOptionType,
            Instant windowStart,
            Instant windowEnd,
            double maxDistanceKm,
            boolean strictVehicleCategory,
            BigDecimal maxFarePerPassenger,
            LocalDate referenceDate,
            Instant now,
            boolean alternativeMode,
            DiagnosticCounters counters
    ) {
        List<CandidateEvaluation> accepted = new ArrayList<>();
        for (Ride ride : candidates) {
            if (ride == null
                    || ride.getDriverProfile() == null
                    || ride.getDriverProfile().getUser() == null
                    || ride.getVehicle() == null) {
                continue;
            }
            if (ride.getStatus() != RideStatus.SCHEDULED || !ride.getDepartureTime().isAfter(now)) {
                counters.rejectedTimeOrStatus++;
                continue;
            }
            if (!isDriverEligible(ride, referenceDate)) {
                counters.rejectedDriverEligibility++;
                continue;
            }
            if (!targetAirportCode.equalsIgnoreCase(ride.getSourceAirportCode())) {
                counters.rejectedAirport++;
                continue;
            }

            Double destDistKm = routeProximityEstimator.estimateDestinationDistanceKm(
                    request.destinationLatitude(),
                    request.destinationLongitude(),
                    ride.getDestinationLatitude(),
                    ride.getDestinationLongitude()
            );
            boolean destCompatible;
            if (destDistKm != null) {
                destCompatible = destDistKm <= maxDistanceKm;
            } else {
                destCompatible = rideMatchingScorer.evaluateDestinationTextSimilarity(ride, request)
                        != RideMatchingScorer.TextMatchLevel.UNRELATED;
            }
            if (!destCompatible) {
                counters.rejectedDestination++;
                continue;
            }

            if (ride.getDepartureTime().isBefore(windowStart) || ride.getDepartureTime().isAfter(windowEnd)) {
                counters.rejectedTimeWindow++;
                continue;
            }

            int effectiveAvailableSeats = computeEffectiveAvailableSeats(ride, now);
            Vehicle vehicle = ride.getVehicle();
            if (effectiveAvailableSeats < request.requestedSeats()
                    || request.requestedSeats() > vehicle.getAllowedRideMitraCapacity()) {
                counters.rejectedSeats++;
                continue;
            }
            if (ride.getAvailableLuggageBags() < request.requiredLuggageBags()) {
                counters.rejectedLuggage++;
                continue;
            }
            if (rideOptionType == RideOptionType.SOLO_RIDE
                    && (ride.getReservedSeatsCount() > 0 || effectiveAvailableSeats < ride.getTotalOfferedSeats())) {
                counters.rejectedCategory++;
                continue;
            }
            if (maxFarePerPassenger != null && ride.getFarePerPassenger().compareTo(maxFarePerPassenger) > 0) {
                continue;
            }
            if (strictVehicleCategory
                    && request.preferredVehicleCategory() != null
                    && vehicle.getVehicleCategory() != request.preferredVehicleCategory()) {
                counters.rejectedCategory++;
                continue;
            }

            Double pickupDistKm = routeProximityEstimator.estimatePickupDistanceKm(
                    request.pickupLatitude(),
                    request.pickupLongitude(),
                    null,
                    null
            );

            List<String> extraNotes = new ArrayList<>();
            if (alternativeMode) {
                if (request.preferredVehicleCategory() != null
                        && vehicle.getVehicleCategory() != request.preferredVehicleCategory()) {
                    extraNotes.add("Relaxed preference: vehicle category (" + vehicle.getVehicleCategory() + ")");
                } else {
                    extraNotes.add("Relaxed preference: extended departure window or area proximity");
                }
            }

            accepted.add(new CandidateEvaluation(ride, destDistKm, pickupDistKm, alternativeMode, extraNotes));
        }
        return accepted;
    }

    private boolean isDriverEligible(Ride ride, LocalDate referenceDate) {
        DriverProfile profile = ride.getDriverProfile();
        User driverUser = profile.getUser();
        Vehicle vehicle = ride.getVehicle();
        if (driverUser.getStatus() != UserStatus.ACTIVE) {
            return false;
        }
        var verification = driverVerificationService.evaluateVerification(
                driverUser,
                profile,
                vehicle,
                referenceDate
        );
        return verification.eligibleForDispatch() && verification.expiredDocuments().isEmpty();
    }

    private int computeEffectiveAvailableSeats(Ride ride, Instant now) {
        int entityAvailable = Math.max(0, ride.getAvailableSeats());
        if (bookingRepository == null || ride.getId() == null) {
            return entityAvailable;
        }
        long activeReserved = bookingRepository.countActiveReservedSeats(ride.getId(), now);
        // When a Mockito test leaves countActiveReservedSeats unstubbed (0), do not loosen entityAvailable;
        // enforce the stricter bound of entityAvailable and (totalOfferedSeats - activeReserved).
        int unreservedFromBookings = Math.max(0, ride.getTotalOfferedSeats() - (int) activeReserved);
        return Math.min(entityAvailable, unreservedFromBookings);
    }

    private List<RideMatchItemResponse> scoreAndRank(
            List<CandidateEvaluation> candidates,
            RideMatchRequest request,
            double maxDistanceKm,
            int maxEarlyMinutes,
            int maxWaitingMinutes,
            int limit
    ) {
        BigDecimal minFare = candidates.stream()
                .map(c -> c.ride().getFarePerPassenger())
                .min(BigDecimal::compareTo)
                .orElse(null);
        BigDecimal maxFare = candidates.stream()
                .map(c -> c.ride().getFarePerPassenger())
                .max(BigDecimal::compareTo)
                .orElse(null);

        return candidates.stream()
                .map(candidate -> rideMatchingScorer.scoreCandidate(
                        candidate.ride(),
                        request,
                        candidate.destinationDistanceKm(),
                        candidate.pickupDistanceKm(),
                        maxDistanceKm,
                        maxEarlyMinutes,
                        maxWaitingMinutes,
                        minFare,
                        maxFare,
                        candidate.alternative(),
                        candidate.extraNotes()
                ))
                .sorted(RideMatchingScorer.RANKING_COMPARATOR)
                .limit(limit)
                .toList();
    }

    private List<String> buildNoMatchReasons(RideMatchDiagnostics d) {
        if (d.totalScheduledRidesExamined() == 0) {
            return List.of("No scheduled rides");
        }
        Set<String> reasons = new LinkedHashSet<>();
        if (d.rejectedAirport() > 0 && d.rejectedAirport() == d.totalScheduledRidesExamined()) {
            reasons.add("Airport mismatch");
        }
        if (d.rejectedDestination() > 0) {
            reasons.add("Destination incompatibility");
        }
        if (d.rejectedTimeWindow() > 0) {
            reasons.add("Departure time mismatch");
        }
        if (d.rejectedSeats() > 0) {
            reasons.add("Insufficient seats");
        }
        if (d.rejectedLuggage() > 0) {
            reasons.add("Insufficient luggage capacity");
        }
        if (d.rejectedCategory() > 0) {
            reasons.add("Ride category incompatible");
        }
        if (d.rejectedDriverEligibility() > 0) {
            reasons.add("Driver verification unavailable");
        }
        if (d.rejectedAirport() > 0) {
            reasons.add("Airport mismatch");
        }
        if (reasons.isEmpty()) {
            reasons.add("No scheduled rides");
        }
        return List.copyOf(reasons);
    }

    private String buildNoMatchSummary(String airportCode, List<String> reasons) {
        if (reasons.isEmpty() || (reasons.size() == 1 && "No scheduled rides".equals(reasons.getFirst()))) {
            return "No scheduled rides are currently available from " + airportCode + ".";
        }
        return "No eligible matching ride found from " + airportCode + ": " + String.join(", ", reasons) + ".";
    }

    private void logDiagnostics(String airportCode, RideOptionType rideOptionType, RideMatchDiagnostics d) {
        log.debug(
                "Matching diagnostics [airport={}, option={}, examined={}, eligible={}, rejDriver={}, rejAirport={}, rejDest={}, rejTime={}, rejSeats={}, rejLuggage={}, rejCategory={}]",
                airportCode,
                rideOptionType,
                d.totalScheduledRidesExamined(),
                d.eligibleRidesReturned(),
                d.rejectedDriverEligibility(),
                d.rejectedAirport(),
                d.rejectedDestination(),
                d.rejectedTimeWindow(),
                d.rejectedSeats(),
                d.rejectedLuggage(),
                d.rejectedCategory()
        );
    }

    private void validateRequest(RideMatchRequest request) {
        if (request == null) {
            throw new InvalidRequestException("Ride match request body is required.");
        }
        if ((request.pickupLatitude() == null) != (request.pickupLongitude() == null)) {
            throw new InvalidRequestException("Pickup latitude and pickup longitude must be provided together.");
        }
        if ((request.destinationLatitude() == null) != (request.destinationLongitude() == null)) {
            throw new InvalidRequestException("Destination latitude and destination longitude must be provided together.");
        }
        String normalizedAirport = request.sourceAirportCode().trim().toUpperCase(Locale.ROOT);
        if (!normalizedAirport.matches("^[A-Z0-9]{3,10}$")) {
            throw new InvalidRequestException("Source airport code must be 3 to 10 alphanumeric characters.");
        }
    }

    private User resolveActivePassenger(String authenticatedEmail) {
        if (authenticatedEmail == null || authenticatedEmail.isBlank()) {
            throw new InvalidRequestException("Authenticated passenger email is required.");
        }
        String normalizedEmail = authenticatedEmail.trim().toLowerCase(Locale.ROOT);
        User user = userRepository.findByEmail(normalizedEmail)
                .orElseThrow(() -> new ResourceNotFoundException("Authenticated passenger user was not found."));

        if (user.getRole() != UserRole.PASSENGER) {
            throw new AccessDeniedException("Only users with the PASSENGER role can match rides.");
        }
        if (user.getStatus() != UserStatus.ACTIVE) {
            throw new AccessDeniedException("Passenger account must be ACTIVE to match rides.");
        }
        return user;
    }

    private Instant maxInstant(Instant a, Instant b) {
        return a.isAfter(b) ? a : b;
    }

    private <T> List<T> safeList(List<T> input) {
        return input == null ? List.of() : input;
    }

    private static class DiagnosticCounters {
        int rejectedDriverEligibility = 0;
        int rejectedAirport = 0;
        int rejectedDestination = 0;
        int rejectedTimeWindow = 0;
        int rejectedTimeOrStatus = 0;
        int rejectedSeats = 0;
        int rejectedLuggage = 0;
        int rejectedCategory = 0;

        RideMatchDiagnostics snapshot(int totalExamined, int eligibleReturned) {
            return new RideMatchDiagnostics(
                    totalExamined,
                    rejectedDriverEligibility,
                    rejectedAirport,
                    rejectedDestination,
                    rejectedTimeWindow + rejectedTimeOrStatus,
                    rejectedSeats,
                    rejectedLuggage,
                    rejectedCategory,
                    eligibleReturned
            );
        }
    }

    public record RideMatchDiagnostics(
            int totalScheduledRidesExamined,
            int rejectedDriverEligibility,
            int rejectedAirport,
            int rejectedDestination,
            int rejectedTimeWindow,
            int rejectedSeats,
            int rejectedLuggage,
            int rejectedCategory,
            int eligibleRidesReturned
    ) {}

    public record MatchEvaluationResult(
            RideMatchResponse response,
            RideMatchDiagnostics diagnostics
    ) {}

    private record CandidateEvaluation(
            Ride ride,
            Double destinationDistanceKm,
            Double pickupDistanceKm,
            boolean alternative,
            List<String> extraNotes
    ) {}
}
