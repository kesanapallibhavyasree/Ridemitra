package com.ridemitra.backend.service;

import com.ridemitra.backend.dto.RideMatchItemResponse;
import com.ridemitra.backend.dto.RideMatchRequest;
import com.ridemitra.backend.dto.RideMatchResponse;
import com.ridemitra.backend.entity.Ride;
import com.ridemitra.backend.entity.User;
import com.ridemitra.backend.entity.Vehicle;
import com.ridemitra.backend.entity.enums.DriverVerificationStatus;
import com.ridemitra.backend.entity.enums.RideOptionType;
import com.ridemitra.backend.entity.enums.RideStatus;
import com.ridemitra.backend.entity.enums.UserRole;
import com.ridemitra.backend.entity.enums.UserStatus;
import com.ridemitra.backend.entity.enums.VehicleCategory;
import com.ridemitra.backend.exception.InvalidRequestException;
import com.ridemitra.backend.exception.ResourceNotFoundException;
import com.ridemitra.backend.repository.RideRepository;
import com.ridemitra.backend.repository.UserRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Read-only passenger ride matching engine.
 * Evaluates scheduled airport rides against geographical proximity (straight-line Haversine),
 * departure window, N-1 seat and luggage capacity, solo/shared rules, and driver compliance.
 * Never mutates rides, reserves seats, or creates bookings.
 */
@Service
public class RideMatchingService {

    private static final int DEFAULT_MAX_EARLY_MINUTES = 15;
    private static final int DEFAULT_MAX_WAITING_MINUTES = 30;
    private static final double DEFAULT_MAX_DISTANCE_KM = 10.0;
    private static final int DEFAULT_LIMIT = 10;
    private static final int ALTERNATIVE_TIME_EXTENSION_MINUTES = 30;
    private static final double ALTERNATIVE_DISTANCE_EXTENSION_KM = 5.0;
    private static final double ALTERNATIVE_MAX_DISTANCE_CAP_KM = 25.0;

    private final UserRepository userRepository;
    private final RideRepository rideRepository;
    private final RouteProximityEstimator routeProximityEstimator;
    private final RideMatchingScorer rideMatchingScorer;
    private final DriverVerificationService driverVerificationService;

    public RideMatchingService(
            UserRepository userRepository,
            RideRepository rideRepository,
            RouteProximityEstimator routeProximityEstimator,
            RideMatchingScorer rideMatchingScorer,
            DriverVerificationService driverVerificationService
    ) {
        this.userRepository = userRepository;
        this.rideRepository = rideRepository;
        this.routeProximityEstimator = routeProximityEstimator;
        this.rideMatchingScorer = rideMatchingScorer;
        this.driverVerificationService = driverVerificationService;
    }

    @Transactional(readOnly = true)
    public RideMatchResponse findMatches(String authenticatedEmail, RideMatchRequest request) {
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

        int altEarlyMinutes = maxEarlyMinutes + ALTERNATIVE_TIME_EXTENSION_MINUTES;
        int altWaitingMinutes = maxWaitingMinutes + ALTERNATIVE_TIME_EXTENSION_MINUTES;
        Instant queryEarliest = includeAlternatives
                ? maxInstant(now, request.preferredDepartureTime().minus(altEarlyMinutes, ChronoUnit.MINUTES))
                : primaryEarliest;
        Instant queryLatest = includeAlternatives
                ? request.preferredDepartureTime().plus(altWaitingMinutes, ChronoUnit.MINUTES)
                : primaryLatest;

        LocalDate today = LocalDate.now();
        List<Ride> candidates = rideRepository.findMatchCandidates(
                RideStatus.SCHEDULED,
                airportCode,
                request.requestedSeats(),
                request.requiredLuggageBags(),
                queryEarliest,
                queryLatest,
                UserStatus.ACTIVE,
                DriverVerificationStatus.APPROVED,
                today
        );

        List<CandidateEvaluation> primaryCandidates = evaluateCandidates(
                candidates,
                request,
                rideOptionType,
                primaryEarliest,
                primaryLatest,
                maxDistanceKm,
                Boolean.TRUE.equals(request.strictVehicleCategory()),
                request.maxFarePerPassenger(),
                today,
                now,
                false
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
            return new RideMatchResponse(
                    rankedMatches.size(),
                    0,
                    rankedMatches,
                    List.of(),
                    String.format("Found %d matching ride(s) from %s.", rankedMatches.size(), airportCode)
            );
        }

        if (!includeAlternatives) {
            return new RideMatchResponse(
                    0,
                    0,
                    List.of(),
                    List.of(),
                    "No matching rides found for the requested criteria."
            );
        }

        double altMaxDistanceKm = Math.min(ALTERNATIVE_MAX_DISTANCE_CAP_KM, maxDistanceKm + ALTERNATIVE_DISTANCE_EXTENSION_KM);
        List<CandidateEvaluation> alternativeCandidates = evaluateCandidates(
                candidates,
                request,
                rideOptionType,
                queryEarliest,
                queryLatest,
                altMaxDistanceKm,
                false, // Relax strict vehicle category in alternatives while preserving all safety & capacity rules
                request.maxFarePerPassenger(),
                today,
                now,
                true
        );

        List<RideMatchItemResponse> rankedAlternatives = scoreAndRank(
                alternativeCandidates,
                request,
                altMaxDistanceKm,
                altEarlyMinutes,
                altWaitingMinutes,
                limit
        );

        String message = rankedAlternatives.isEmpty()
                ? "No eligible rides or alternatives found for the requested route and capacity."
                : String.format(
                        "No exact matches found; returning %d eligible alternative(s) with relaxed timing or proximity.",
                        rankedAlternatives.size()
                );

        return new RideMatchResponse(
                0,
                rankedAlternatives.size(),
                List.of(),
                rankedAlternatives,
                message
        );
    }

    private List<CandidateEvaluation> evaluateCandidates(
            List<Ride> candidates,
            RideMatchRequest request,
            RideOptionType rideOptionType,
            Instant windowStart,
            Instant windowEnd,
            double maxDistanceKm,
            boolean strictVehicleCategory,
            BigDecimal maxFarePerPassenger,
            LocalDate referenceDate,
            Instant now,
            boolean alternativeMode
    ) {
        List<CandidateEvaluation> accepted = new ArrayList<>();
        for (Ride ride : candidates) {
            if (!passesHardSafetyAndCapacityRules(ride, request, rideOptionType, referenceDate, now)) {
                continue;
            }
            if (ride.getDepartureTime().isBefore(windowStart) || ride.getDepartureTime().isAfter(windowEnd)) {
                continue;
            }
            if (maxFarePerPassenger != null && ride.getFarePerPassenger().compareTo(maxFarePerPassenger) > 0) {
                continue;
            }
            if (strictVehicleCategory
                    && request.preferredVehicleCategory() != null
                    && ride.getVehicle().getVehicleCategory() != request.preferredVehicleCategory()) {
                continue;
            }

            Double destDistKm = routeProximityEstimator.estimateDestinationDistanceKm(
                    request.destinationLatitude(),
                    request.destinationLongitude(),
                    ride.getDestinationLatitude(),
                    ride.getDestinationLongitude()
            );

            if (destDistKm != null) {
                if (destDistKm > maxDistanceKm) {
                    continue;
                }
            } else {
                RideMatchingScorer.TextMatchLevel textMatch =
                        rideMatchingScorer.evaluateDestinationTextSimilarity(ride, request);
                if (textMatch == RideMatchingScorer.TextMatchLevel.UNRELATED) {
                    continue;
                }
            }

            // Phase 5.9 Ride does not yet store pickup lat/lon; estimator returns null safely and scorer uses terminal/pillar fallback
            Double pickupDistKm = routeProximityEstimator.estimatePickupDistanceKm(
                    request.pickupLatitude(),
                    request.pickupLongitude(),
                    null,
                    null
            );

            List<String> extraNotes = new ArrayList<>();
            if (alternativeMode) {
                if (request.preferredVehicleCategory() != null
                        && ride.getVehicle().getVehicleCategory() != request.preferredVehicleCategory()) {
                    extraNotes.add("Alternative vehicle category: " + ride.getVehicle().getVehicleCategory());
                } else {
                    extraNotes.add("Alternative match with relaxed time or proximity window");
                }
            }

            accepted.add(new CandidateEvaluation(ride, destDistKm, pickupDistKm, alternativeMode, extraNotes));
        }
        return accepted;
    }

    private boolean passesHardSafetyAndCapacityRules(
            Ride ride,
            RideMatchRequest request,
            RideOptionType rideOptionType,
            LocalDate referenceDate,
            Instant now
    ) {
        if (ride.getStatus() != RideStatus.SCHEDULED || !ride.getDepartureTime().isAfter(now)) {
            return false;
        }
        Vehicle vehicle = ride.getVehicle();
        if (ride.getAvailableSeats() < request.requestedSeats()
                || request.requestedSeats() > vehicle.getAllowedRideMitraCapacity()) {
            return false;
        }
        if (ride.getAvailableLuggageBags() < request.requiredLuggageBags()) {
            return false;
        }
        if (rideOptionType == RideOptionType.SOLO_RIDE && ride.getReservedSeatsCount() > 0) {
            return false;
        }
        if (ride.getDriverProfile().getUser().getStatus() != UserStatus.ACTIVE) {
            return false;
        }
        var verification = driverVerificationService.evaluateVerification(
                ride.getDriverProfile().getUser(),
                ride.getDriverProfile(),
                vehicle,
                referenceDate
        );
        return verification.eligibleForDispatch() && verification.expiredDocuments().isEmpty();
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

    private record CandidateEvaluation(
            Ride ride,
            Double destinationDistanceKm,
            Double pickupDistanceKm,
            boolean alternative,
            List<String> extraNotes
    ) {}
}
