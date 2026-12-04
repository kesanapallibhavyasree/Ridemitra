package com.ridemitra.backend.service;

import com.ridemitra.backend.dto.CancelRideRequest;
import com.ridemitra.backend.dto.CreateRideRequest;
import com.ridemitra.backend.dto.DriverRideResponse;
import com.ridemitra.backend.dto.PagedResponse;
import com.ridemitra.backend.dto.UpdateRideRequest;
import com.ridemitra.backend.dto.UpdateRideSeatsRequest;
import com.ridemitra.backend.dto.UpdateRideStatusRequest;
import com.ridemitra.backend.entity.DriverProfile;
import com.ridemitra.backend.entity.Ride;
import com.ridemitra.backend.entity.Vehicle;
import com.ridemitra.backend.entity.enums.RideStatus;
import com.ridemitra.backend.exception.InvalidRequestException;
import com.ridemitra.backend.exception.ResourceNotFoundException;
import com.ridemitra.backend.repository.DriverProfileRepository;
import com.ridemitra.backend.repository.RideRepository;
import com.ridemitra.backend.repository.VehicleRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Locale;

/**
 * Service handling airport ride creation, ownership-scoped management, N-1 seat reconfiguration,
 * and lifecycle status transitions for verified, eligible RideMitra drivers.
 */
@Service
public class DriverRideService {

    private static final long MIN_DEPARTURE_LEAD_MINUTES = 15;
    private static final int MAX_PAGE_SIZE = 100;

    private final DriverIdentityResolver driverIdentityResolver;
    private final DriverVerificationService driverVerificationService;
    private final DriverProfileRepository driverProfileRepository;
    private final VehicleRepository vehicleRepository;
    private final RideRepository rideRepository;
    private final CancellationAndRefundService cancellationAndRefundService;

    public DriverRideService(
            DriverIdentityResolver driverIdentityResolver,
            DriverVerificationService driverVerificationService,
            DriverProfileRepository driverProfileRepository,
            VehicleRepository vehicleRepository,
            RideRepository rideRepository,
            CancellationAndRefundService cancellationAndRefundService
    ) {
        this.driverIdentityResolver = driverIdentityResolver;
        this.driverVerificationService = driverVerificationService;
        this.driverProfileRepository = driverProfileRepository;
        this.vehicleRepository = vehicleRepository;
        this.rideRepository = rideRepository;
        this.cancellationAndRefundService = cancellationAndRefundService;
    }

    @Transactional
    public DriverRideResponse createRide(String authenticatedEmail, CreateRideRequest request) {
        driverVerificationService.assertDriverEligibleForRides(authenticatedEmail);
        DriverIdentityResolver.DriverAccountContext context =
                driverIdentityResolver.resolveAuthenticatedDriver(authenticatedEmail);
        DriverProfile driverProfile = context.profile();

        Vehicle vehicle = vehicleRepository.findByDriverProfileId(driverProfile.getId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "A registered commercial vehicle is required before creating a ride."
                ));

        validateFutureDeparture(request.departureTime());

        String airportCode = request.sourceAirportCode().trim().toUpperCase(Locale.ROOT);
        String airportName = trimToNull(request.sourceAirportName());
        String pickupTerminal = driverIdentityResolver.trimAndValidateLength(
                request.pickupTerminal(), 2, 80, "Pickup terminal"
        );
        String pickupPillar = trimToNull(request.pickupPillar());
        String destinationName = driverIdentityResolver.trimAndValidateLength(
                request.destinationName(), 2, 150, "Destination name"
        );
        String destinationLocality = driverIdentityResolver.trimAndValidateLength(
                request.destinationLocality(), 2, 120, "Destination locality"
        );
        String rideNotes = trimToNull(request.rideNotes());

        Ride ride = new Ride(
                driverProfile,
                vehicle,
                airportCode,
                airportName,
                pickupTerminal,
                pickupPillar,
                destinationName,
                destinationLocality,
                request.departureTime(),
                request.totalOfferedSeats(),
                request.availableLuggageBags(),
                request.farePerPassenger(),
                rideNotes
        );
        ride.setDestinationLatitude(request.destinationLatitude());
        ride.setDestinationLongitude(request.destinationLongitude());
        ride.setEstimatedDistanceKm(request.estimatedDistanceKm());
        ride.setEstimatedDurationMinutes(request.estimatedDurationMinutes());

        Ride saved = rideRepository.save(ride);
        return DriverRideResponse.from(saved != null ? saved : ride);
    }

    @Transactional(readOnly = true)
    public PagedResponse<DriverRideResponse> listMyRides(
            String authenticatedEmail,
            RideStatus status,
            Instant fromTime,
            Instant toTime,
            int page,
            int size
    ) {
        DriverIdentityResolver.DriverAccountContext context =
                driverIdentityResolver.resolveAuthenticatedDriver(authenticatedEmail);

        if (fromTime != null && toTime != null && toTime.isBefore(fromTime)) {
            throw new InvalidRequestException("End time filter must not be before start time filter.");
        }
        Pageable pageable = buildPageable(page, size);

        Page<Ride> rides = rideRepository.findDriverRidesFiltered(
                context.profile().getId(),
                status,
                fromTime,
                toTime,
                pageable
        );
        return PagedResponse.from(rides, DriverRideResponse::from);
    }

    @Transactional(readOnly = true)
    public DriverRideResponse getMyRide(String authenticatedEmail, Long rideId) {
        DriverIdentityResolver.DriverAccountContext context =
                driverIdentityResolver.resolveAuthenticatedDriver(authenticatedEmail);
        Ride ride = findOwnedRide(rideId, context.profile().getId());
        return DriverRideResponse.from(ride);
    }

    @Transactional
    public DriverRideResponse updateMyRide(
            String authenticatedEmail,
            Long rideId,
            UpdateRideRequest request
    ) {
        if (request == null || !hasUpdatableField(request)) {
            throw new InvalidRequestException("At least one ride field must be provided for update.");
        }

        DriverIdentityResolver.DriverAccountContext context =
                driverIdentityResolver.resolveAuthenticatedDriver(authenticatedEmail);
        Ride ride = findOwnedRide(rideId, context.profile().getId());
        ride.assertEditable("ride details");

        if (request.pickupTerminal() != null) {
            ride.setPickupTerminal(driverIdentityResolver.trimAndValidateLength(
                    request.pickupTerminal(), 2, 80, "Pickup terminal"
            ));
        }
        if (request.pickupPillar() != null) {
            ride.setPickupPillar(trimToNull(request.pickupPillar()));
        }
        if (request.destinationName() != null) {
            ride.setDestinationName(driverIdentityResolver.trimAndValidateLength(
                    request.destinationName(), 2, 150, "Destination name"
            ));
        }
        if (request.destinationLocality() != null) {
            ride.setDestinationLocality(driverIdentityResolver.trimAndValidateLength(
                    request.destinationLocality(), 2, 120, "Destination locality"
            ));
        }
        if (request.destinationLatitude() != null) {
            ride.setDestinationLatitude(request.destinationLatitude());
        }
        if (request.destinationLongitude() != null) {
            ride.setDestinationLongitude(request.destinationLongitude());
        }
        if (request.estimatedDistanceKm() != null) {
            ride.setEstimatedDistanceKm(request.estimatedDistanceKm());
        }
        if (request.estimatedDurationMinutes() != null) {
            ride.setEstimatedDurationMinutes(request.estimatedDurationMinutes());
        }
        if (request.departureTime() != null) {
            validateFutureDeparture(request.departureTime());
            ride.setDepartureTime(request.departureTime());
        }
        if (request.totalOfferedSeats() != null) {
            ride.reconfigureOfferedSeats(request.totalOfferedSeats());
        }
        if (request.availableLuggageBags() != null) {
            ride.updateLuggageCapacity(request.availableLuggageBags());
        }
        if (request.farePerPassenger() != null) {
            ride.updateFarePerPassenger(request.farePerPassenger());
        }
        if (request.rideNotes() != null) {
            ride.setRideNotes(trimToNull(request.rideNotes()));
        }

        Ride saved = rideRepository.save(ride);
        return DriverRideResponse.from(saved != null ? saved : ride);
    }

    @Transactional
    public DriverRideResponse updateRideSeats(
            String authenticatedEmail,
            Long rideId,
            UpdateRideSeatsRequest request
    ) {
        DriverIdentityResolver.DriverAccountContext context =
                driverIdentityResolver.resolveAuthenticatedDriver(authenticatedEmail);
        Ride ride = findOwnedRide(rideId, context.profile().getId());
        ride.reconfigureOfferedSeats(request.totalOfferedSeats());

        Ride saved = rideRepository.save(ride);
        return DriverRideResponse.from(saved != null ? saved : ride);
    }

    @Transactional
    public DriverRideResponse updateRideStatus(
            String authenticatedEmail,
            Long rideId,
            UpdateRideStatusRequest request
    ) {
        DriverIdentityResolver.DriverAccountContext context =
                driverIdentityResolver.resolveAuthenticatedDriver(authenticatedEmail);
        DriverProfile driverProfile = context.profile();
        Ride ride = findOwnedRide(rideId, driverProfile.getId());

        RideStatus targetStatus = request.status();
        if (targetStatus == RideStatus.IN_PROGRESS) {
            driverVerificationService.assertDriverEligibleForRides(authenticatedEmail);
            ride.startRide(Instant.now());
        } else if (targetStatus == RideStatus.COMPLETED) {
            ride.completeRide(Instant.now());
            driverProfile.setCompletedRidesCount(driverProfile.getCompletedRidesCount() + 1);
            driverProfileRepository.save(driverProfile);
        } else if (targetStatus == RideStatus.CANCELLED) {
            throw new InvalidRequestException(
                    "Use POST /api/driver/rides/{rideId}/cancel with a cancellation reason to cancel a ride."
            );
        } else {
            throw new InvalidRequestException(
                    "Ride status " + targetStatus + " cannot be set manually via status transition."
            );
        }

        Ride saved = rideRepository.save(ride);
        return DriverRideResponse.from(saved != null ? saved : ride);
    }

    @Transactional
    public DriverRideResponse cancelRide(
            String authenticatedEmail,
            Long rideId,
            CancelRideRequest request
    ) {
        DriverIdentityResolver.DriverAccountContext context =
                driverIdentityResolver.resolveAuthenticatedDriver(authenticatedEmail);
        Ride ride = findOwnedRide(rideId, context.profile().getId());
        Ride lockedRide = rideRepository.findByIdForUpdate(ride.getId()).orElse(ride);

        String reason = driverIdentityResolver.trimAndValidateLength(
                request.reason(), 10, 255, "Cancellation reason"
        );
        if (lockedRide.getStatus().isTerminal() || lockedRide.getStatus() == RideStatus.IN_PROGRESS) {
            lockedRide.cancelRide(reason, Instant.now());
        }

        Instant now = Instant.now();
        cancellationAndRefundService.cancelActiveBookingsForDriverRide(
                lockedRide,
                context.user().getId(),
                reason,
                now
        );
        lockedRide.cancelRide(reason, now);

        Ride saved = rideRepository.save(lockedRide);
        return DriverRideResponse.from(saved != null ? saved : lockedRide);
    }

    private Ride findOwnedRide(Long rideId, Long driverProfileId) {
        if (rideId == null) {
            throw new InvalidRequestException("Ride ID is required.");
        }
        Ride ride = rideRepository.findByIdWithDetails(rideId)
                .orElseThrow(() -> new ResourceNotFoundException("Ride not found with ID: " + rideId));

        if (!ride.getDriverProfile().getId().equals(driverProfileId)) {
            throw new AccessDeniedException("You do not have permission to access or modify another driver's ride.");
        }
        return ride;
    }

    private void validateFutureDeparture(Instant departureTime) {
        Instant minAllowed = Instant.now().plus(MIN_DEPARTURE_LEAD_MINUTES, ChronoUnit.MINUTES);
        if (departureTime == null || departureTime.isBefore(minAllowed)) {
            throw new InvalidRequestException(
                    String.format("Departure time must be at least %d minutes in the future.", MIN_DEPARTURE_LEAD_MINUTES)
            );
        }
    }

    private boolean hasUpdatableField(UpdateRideRequest request) {
        return request.pickupTerminal() != null
                || request.pickupPillar() != null
                || request.destinationName() != null
                || request.destinationLocality() != null
                || request.destinationLatitude() != null
                || request.destinationLongitude() != null
                || request.estimatedDistanceKm() != null
                || request.estimatedDurationMinutes() != null
                || request.departureTime() != null
                || request.totalOfferedSeats() != null
                || request.availableLuggageBags() != null
                || request.farePerPassenger() != null
                || request.rideNotes() != null;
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
        return PageRequest.of(page, size, Sort.by(Sort.Direction.ASC, "departureTime", "id"));
    }

    private String trimToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }
}
