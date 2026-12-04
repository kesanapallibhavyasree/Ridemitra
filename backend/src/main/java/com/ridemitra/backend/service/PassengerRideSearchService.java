package com.ridemitra.backend.service;

import com.ridemitra.backend.dto.DriverVerificationStatusResponse;
import com.ridemitra.backend.dto.PagedResponse;
import com.ridemitra.backend.dto.PassengerRideSearchResponse;
import com.ridemitra.backend.entity.Ride;
import com.ridemitra.backend.entity.User;
import com.ridemitra.backend.entity.enums.DriverVerificationStatus;
import com.ridemitra.backend.entity.enums.RideStatus;
import com.ridemitra.backend.entity.enums.UserRole;
import com.ridemitra.backend.entity.enums.UserStatus;
import com.ridemitra.backend.entity.enums.VehicleCategory;
import com.ridemitra.backend.exception.InvalidRequestException;
import com.ridemitra.backend.exception.ResourceNotFoundException;
import com.ridemitra.backend.repository.RideRepository;
import com.ridemitra.backend.repository.UserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Locale;

/**
 * Service enabling authenticated passengers to search and inspect eligible,
 * available airport rides without exposing sensitive driver KYC data.
 */
@Service
public class PassengerRideSearchService {

    private static final int MAX_PAGE_SIZE = 100;

    private final UserRepository userRepository;
    private final RideRepository rideRepository;
    private final DriverVerificationService driverVerificationService;

    public PassengerRideSearchService(
            UserRepository userRepository,
            RideRepository rideRepository,
            DriverVerificationService driverVerificationService
    ) {
        this.userRepository = userRepository;
        this.rideRepository = rideRepository;
        this.driverVerificationService = driverVerificationService;
    }

    @Transactional(readOnly = true)
    public PagedResponse<PassengerRideSearchResponse> searchAvailableRides(
            String authenticatedEmail,
            String airportCode,
            String destination,
            Instant departureFrom,
            Instant departureTo,
            VehicleCategory vehicleCategory,
            Integer minSeats,
            BigDecimal maxFare,
            int page,
            int size
    ) {
        resolveActivePassenger(authenticatedEmail);

        boolean hasAirport = airportCode != null && !airportCode.isBlank();
        String normalizedAirportCode = "";
        if (hasAirport) {
            normalizedAirportCode = airportCode.trim().toUpperCase(Locale.ROOT);
            if (!normalizedAirportCode.matches("^[A-Z0-9]{3,10}$")) {
                throw new InvalidRequestException("Airport code must be 3 to 10 alphanumeric characters.");
            }
        }

        boolean hasDestination = destination != null && !destination.isBlank();
        String destinationPattern = "";
        if (hasDestination) {
            String trimmedDest = destination.trim();
            if (trimmedDest.length() > 120) {
                throw new InvalidRequestException("Destination search query must not exceed 120 characters.");
            }
            destinationPattern = "%" + trimmedDest.toLowerCase(Locale.ROOT) + "%";
        }

        Instant effectiveFrom = departureFrom != null ? departureFrom : Instant.now();
        if (departureTo != null && departureTo.isBefore(effectiveFrom)) {
            throw new InvalidRequestException("Departure end time must not be before departure start time.");
        }

        int effectiveMinSeats = minSeats != null ? minSeats : 1;
        if (effectiveMinSeats < 1 || effectiveMinSeats > 7) {
            throw new InvalidRequestException("Minimum required seats must be between 1 and 7.");
        }

        if (maxFare != null && maxFare.compareTo(BigDecimal.ONE) < 0) {
            throw new InvalidRequestException("Maximum fare filter must be at least 1.00.");
        }

        Pageable pageable = buildPageable(page, size);

        Page<Ride> eligibleRides = rideRepository.searchEligibleRides(
                RideStatus.SCHEDULED,
                effectiveMinSeats,
                effectiveFrom,
                departureTo,
                UserStatus.ACTIVE,
                DriverVerificationStatus.APPROVED,
                LocalDate.now(),
                hasAirport,
                normalizedAirportCode,
                hasDestination,
                destinationPattern,
                vehicleCategory,
                maxFare,
                pageable
        );
        return PagedResponse.from(eligibleRides, PassengerRideSearchResponse::from);
    }

    @Transactional(readOnly = true)
    public PassengerRideSearchResponse getEligibleRideDetails(String authenticatedEmail, Long rideId) {
        resolveActivePassenger(authenticatedEmail);
        if (rideId == null) {
            throw new InvalidRequestException("Ride ID is required.");
        }

        Ride ride = rideRepository.findByIdWithDetails(rideId)
                .orElseThrow(() -> new ResourceNotFoundException("Ride not found with ID: " + rideId));

        DriverVerificationStatusResponse driverEligibility = driverVerificationService.evaluateVerification(
                ride.getDriverProfile().getUser(),
                ride.getDriverProfile(),
                ride.getVehicle(),
                LocalDate.now()
        );

        boolean eligibleForDiscovery = ride.getStatus() == RideStatus.SCHEDULED
                && ride.getAvailableSeats() >= 1
                && ride.getDepartureTime().isAfter(Instant.now())
                && driverEligibility.eligibleForDispatch()
                && driverEligibility.expiredDocuments().isEmpty()
                && ride.getDriverProfile().getUser().getStatus() == UserStatus.ACTIVE;

        if (!eligibleForDiscovery) {
            throw new ResourceNotFoundException("Eligible available ride not found with ID: " + rideId);
        }

        return PassengerRideSearchResponse.from(ride);
    }

    private User resolveActivePassenger(String authenticatedEmail) {
        if (authenticatedEmail == null || authenticatedEmail.isBlank()) {
            throw new InvalidRequestException("Authenticated passenger email is required.");
        }
        String normalizedEmail = authenticatedEmail.trim().toLowerCase(Locale.ROOT);
        User user = userRepository.findByEmail(normalizedEmail)
                .orElseThrow(() -> new ResourceNotFoundException("Authenticated passenger user was not found."));

        if (user.getRole() != UserRole.PASSENGER) {
            throw new AccessDeniedException("Only users with the PASSENGER role can search rides.");
        }
        if (user.getStatus() != UserStatus.ACTIVE) {
            throw new AccessDeniedException("Passenger account must be ACTIVE to search rides.");
        }
        return user;
    }

    private Pageable buildPageable(int page, int size) {
        if (page < 0) {
            throw new InvalidRequestException("Page index must not be negative.");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new InvalidRequestException(
                    String.format("Page size must be between 1 and %d.", MAX_PAGE_SIZE)
            );
        }
        return PageRequest.of(page, size, Sort.by(Sort.Direction.ASC, "departureTime", "farePerPassenger", "id"));
    }
}
