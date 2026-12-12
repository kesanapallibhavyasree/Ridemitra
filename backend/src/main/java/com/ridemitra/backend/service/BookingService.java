package com.ridemitra.backend.service;

import com.ridemitra.backend.dto.BookingResponse;
import com.ridemitra.backend.dto.CreateBookingRequest;
import com.ridemitra.backend.dto.DriverBookingSummaryResponse;
import com.ridemitra.backend.dto.PagedResponse;
import com.ridemitra.backend.entity.Booking;
import com.ridemitra.backend.entity.PassengerProfile;
import com.ridemitra.backend.entity.Ride;
import com.ridemitra.backend.entity.User;
import com.ridemitra.backend.entity.Vehicle;
import com.ridemitra.backend.entity.enums.BookingStatus;
import com.ridemitra.backend.entity.enums.RideOptionType;
import com.ridemitra.backend.entity.enums.RideStatus;
import com.ridemitra.backend.entity.enums.UserRole;
import com.ridemitra.backend.entity.enums.UserStatus;
import com.ridemitra.backend.exception.InvalidRequestException;
import com.ridemitra.backend.exception.ResourceNotFoundException;
import com.ridemitra.backend.repository.BookingRepository;
import com.ridemitra.backend.repository.PassengerProfileRepository;
import com.ridemitra.backend.repository.RideRepository;
import com.ridemitra.backend.repository.UserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/**
 * Transactional booking service managing seat/luggage reservations with pessimistic
 * and optimistic locking, idempotency, SOLO10/SHARED_POOL pricing, and 10-minute payment expiry.
 */
@Service
public class BookingService {

    public static final long PAYMENT_DEADLINE_MINUTES = 10;
    private static final int MAX_PAGE_SIZE = 100;
    private static final ZoneId AIRPORT_ZONE = ZoneId.of("Asia/Kolkata");

    private final UserRepository userRepository;
    private final PassengerProfileRepository passengerProfileRepository;
    private final RideRepository rideRepository;
    private final BookingRepository bookingRepository;
    private final DriverVerificationService driverVerificationService;
    private final DriverIdentityResolver driverIdentityResolver;
    private final AdminIdentityResolver adminIdentityResolver;
    private final BookingPricingService bookingPricingService;

    public BookingService(
            UserRepository userRepository,
            PassengerProfileRepository passengerProfileRepository,
            RideRepository rideRepository,
            BookingRepository bookingRepository,
            DriverVerificationService driverVerificationService,
            DriverIdentityResolver driverIdentityResolver,
            AdminIdentityResolver adminIdentityResolver,
            BookingPricingService bookingPricingService
    ) {
        this.userRepository = userRepository;
        this.passengerProfileRepository = passengerProfileRepository;
        this.rideRepository = rideRepository;
        this.bookingRepository = bookingRepository;
        this.driverVerificationService = driverVerificationService;
        this.driverIdentityResolver = driverIdentityResolver;
        this.adminIdentityResolver = adminIdentityResolver;
        this.bookingPricingService = bookingPricingService;
    }

    @Transactional
    public BookingResponse createBooking(String authenticatedEmail, CreateBookingRequest request) {
        PassengerContext passenger = resolveActivePassenger(authenticatedEmail);
        String idempotencyKey = request.idempotencyKey().trim();

        Optional<Booking> existingByKey = bookingRepository.findByIdempotencyKeyWithDetails(idempotencyKey);
        if (existingByKey.isPresent()) {
            Booking existing = existingByKey.get();
            if (!existing.getPassengerProfile().getId().equals(passenger.profile().getId())) {
                throw new AccessDeniedException("Idempotency key belongs to another passenger.");
            }
            return BookingResponse.from(existing);
        }

        if (request.rideId() == null || request.rideId() <= 0) {
            throw new InvalidRequestException("Valid Ride ID must be greater than zero.");
        }

        // Acquire PESSIMISTIC_WRITE lock on Ride (combined with @Version optimistic locking)
        Ride ride = rideRepository.findByIdForUpdate(request.rideId())
                .orElseThrow(() -> new ResourceNotFoundException("Ride not found with ID: " + request.rideId()));

        Instant now = Instant.now();
        validateRideAndDriverEligibility(ride, now);

        boolean duplicateActiveBooking = bookingRepository.existsByRideIdAndPassengerProfileIdAndStatusIn(
                ride.getId(),
                passenger.profile().getId(),
                List.of(BookingStatus.PENDING_PAYMENT, BookingStatus.CONFIRMED)
        );
        if (duplicateActiveBooking) {
            throw new InvalidRequestException("You already have an active booking on this ride.");
        }

        Vehicle vehicle = ride.getVehicle();
        int requestedSeats = request.requestedSeats();
        if (requestedSeats > vehicle.getAllowedRideMitraCapacity()) {
            throw new InvalidRequestException(
                    String.format(
                            "Requested seats (%d) exceed the vehicle's RideMitra N-1 capacity (%d).",
                            requestedSeats,
                            vehicle.getAllowedRideMitraCapacity()
                    )
            );
        }

        if (request.rideOptionType() == RideOptionType.SOLO_RIDE) {
            if (ride.getReservedSeatsCount() > 0) {
                throw new InvalidRequestException("SOLO_RIDE requires an unshared ride with zero existing reservations.");
            }
            if (requestedSeats > ride.getTotalOfferedSeats()) {
                throw new InvalidRequestException("Requested seats exceed the ride's total offered seats.");
            }
        }

        BookingPricingService.BookingPricingBreakdown pricing = bookingPricingService.calculateBookingPricing(
                ride,
                request.rideOptionType(),
                requestedSeats
        );

        // Immediately reserve seats (all offered seats for SOLO_RIDE, requestedSeats for SHARED_POOL) and luggage
        ride.reserveCapacity(pricing.seatsToReserve(), request.luggageBagsBooked());
        rideRepository.save(ride);

        String bookingReference = generateBookingReference();
        Instant expiresAt = now.plus(PAYMENT_DEADLINE_MINUTES, ChronoUnit.MINUTES);

        Booking booking = new Booking(
                bookingReference,
                idempotencyKey,
                ride,
                passenger.profile(),
                request.rideOptionType(),
                requestedSeats,
                pricing.seatsToReserve(),
                request.luggageBagsBooked(),
                pricing.unitFare(),
                pricing.originalAmount(),
                pricing.discountCode(),
                pricing.discountPercent(),
                pricing.discountAmount(),
                pricing.finalAmount(),
                pricing.advanceAmount(),
                pricing.remainingAmount(),
                expiresAt
        );

        Booking saved = bookingRepository.save(booking);
        return BookingResponse.from(saved != null ? saved : booking);
    }

    @Transactional(readOnly = true)
    public PagedResponse<BookingResponse> listPassengerBookings(
            String authenticatedEmail,
            BookingStatus status,
            int page,
            int size
    ) {
        PassengerContext passenger = resolveActivePassenger(authenticatedEmail);
        Pageable pageable = buildPageable(page, size);
        Page<Booking> bookings = bookingRepository.findPassengerBookingsFiltered(
                passenger.profile().getId(),
                status,
                pageable
        );
        return PagedResponse.from(bookings, BookingResponse::from);
    }

    @Transactional(readOnly = true)
    public BookingResponse getPassengerBooking(String authenticatedEmail, Long bookingId) {
        PassengerContext passenger = resolveActivePassenger(authenticatedEmail);
        Booking booking = findBookingOrThrow(bookingId);
        if (!booking.getPassengerProfile().getId().equals(passenger.profile().getId())) {
            throw new AccessDeniedException("You do not have permission to access another passenger's booking.");
        }
        return BookingResponse.from(booking);
    }

    @Transactional(readOnly = true)
    public PagedResponse<DriverBookingSummaryResponse> listDriverRideBookings(
            String authenticatedEmail,
            Long rideId,
            BookingStatus status,
            int page,
            int size
    ) {
        DriverIdentityResolver.DriverAccountContext driver =
                driverIdentityResolver.resolveAuthenticatedDriver(authenticatedEmail);
        Ride ride = rideRepository.findByIdWithDetails(rideId)
                .orElseThrow(() -> new ResourceNotFoundException("Ride not found with ID: " + rideId));

        if (!ride.getDriverProfile().getId().equals(driver.profile().getId())) {
            throw new AccessDeniedException("You do not have permission to view bookings for another driver's ride.");
        }

        Pageable pageable = buildPageable(page, size);
        Page<Booking> bookings = bookingRepository.findDriverRideBookingsFiltered(rideId, status, pageable);
        return PagedResponse.from(bookings, DriverBookingSummaryResponse::from);
    }

    @Transactional(readOnly = true)
    public PagedResponse<DriverBookingSummaryResponse> listAllDriverBookings(
            String authenticatedEmail,
            BookingStatus status,
            int page,
            int size
    ) {
        DriverIdentityResolver.DriverAccountContext driver =
                driverIdentityResolver.resolveAuthenticatedDriver(authenticatedEmail);
        Pageable pageable = buildPageable(page, size);
        Page<Booking> bookings = bookingRepository.findAllDriverBookingsFiltered(
                driver.profile().getId(),
                status,
                pageable
        );
        return PagedResponse.from(bookings, DriverBookingSummaryResponse::from);
    }

    @Transactional(readOnly = true)
    public PagedResponse<BookingResponse> listAllBookingsAdmin(
            String authenticatedEmail,
            BookingStatus status,
            Long rideId,
            int page,
            int size
    ) {
        adminIdentityResolver.resolveActiveAdmin(authenticatedEmail);
        Pageable pageable = buildPageable(page, size);
        Page<Booking> bookings = bookingRepository.findAllAdminFiltered(status, rideId, pageable);
        return PagedResponse.from(bookings, BookingResponse::from);
    }

    @Transactional
    public int expireOverduePendingBookings() {
        Instant now = Instant.now();
        List<Booking> overdue = bookingRepository.findExpiredPendingBookings(BookingStatus.PENDING_PAYMENT, now);
        int expiredCount = 0;
        for (Booking booking : overdue) {
            if (expireBookingEntityIfOverdue(booking, now)) {
                expiredCount++;
            }
        }
        return expiredCount;
    }

    @Transactional
    public boolean expireBookingIfOverdue(Long bookingId, Instant referenceTime) {
        if (bookingId == null) {
            return false;
        }
        Instant effectiveNow = referenceTime != null ? referenceTime : Instant.now();
        Booking booking = bookingRepository.findByIdWithDetails(bookingId).orElse(null);
        return booking != null && expireBookingEntityIfOverdue(booking, effectiveNow);
    }

    private boolean expireBookingEntityIfOverdue(Booking booking, Instant now) {
        if (booking.getStatus() != BookingStatus.PENDING_PAYMENT || !booking.isPaymentExpired(now)) {
            return false;
        }
        Ride ride = rideRepository.findByIdForUpdate(booking.getRide().getId())
                .orElse(booking.getRide());
        if (ride.getStatus().isEditable()) {
            ride.releaseCapacity(booking.getSeatsBooked(), booking.getLuggageBagsBooked());
            rideRepository.save(ride);
        }
        booking.expire("Payment deadline (10 minutes) expired.", now);
        bookingRepository.save(booking);
        return true;
    }

    private void validateRideAndDriverEligibility(Ride ride, Instant now) {
        if (ride.getStatus() != RideStatus.SCHEDULED) {
            throw new InvalidRequestException("Ride is not open for booking (current status: " + ride.getStatus() + ").");
        }
        if (!ride.getDepartureTime().isAfter(now)) {
            throw new InvalidRequestException("Cannot book a ride whose departure time has already passed.");
        }
        var verification = driverVerificationService.evaluateVerification(
                ride.getDriverProfile().getUser(),
                ride.getDriverProfile(),
                ride.getVehicle(),
                LocalDate.now(AIRPORT_ZONE)
        );
        if (!verification.eligibleForDispatch()
                || !verification.expiredDocuments().isEmpty()
                || ride.getDriverProfile().getUser().getStatus() != UserStatus.ACTIVE) {
            throw new InvalidRequestException("Driver or vehicle is not currently eligible for bookings.");
        }
    }

    public Booking findBookingOrThrow(Long bookingId) {
        if (bookingId == null) {
            throw new InvalidRequestException("Booking ID is required.");
        }
        return bookingRepository.findByIdWithDetails(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found with ID: " + bookingId));
    }

    public PassengerContext resolveActivePassenger(String authenticatedEmail) {
        if (authenticatedEmail == null || authenticatedEmail.isBlank()) {
            throw new InvalidRequestException("Authenticated passenger email is required.");
        }
        String normalizedEmail = authenticatedEmail.trim().toLowerCase(Locale.ROOT);
        User user = userRepository.findByEmail(normalizedEmail)
                .orElseThrow(() -> new ResourceNotFoundException("Authenticated passenger user was not found."));

        if (user.getRole() != UserRole.PASSENGER) {
            throw new AccessDeniedException("Only users with the PASSENGER role can manage passenger bookings.");
        }
        if (user.getStatus() != UserStatus.ACTIVE) {
            throw new AccessDeniedException("Passenger account must be ACTIVE to perform booking operations.");
        }
        PassengerProfile profile = passengerProfileRepository.findByUserId(user.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Passenger profile not found for the authenticated user."));
        return new PassengerContext(user, profile);
    }

    private Pageable buildPageable(int page, int size) {
        if (page < 0) {
            throw new InvalidRequestException("Page index must not be negative.");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new InvalidRequestException(String.format("Page size must be between 1 and %d.", MAX_PAGE_SIZE));
        }
        return PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt", "id"));
    }

    private String generateBookingReference() {
        return "BK-RM-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase(Locale.ROOT);
    }

    public record PassengerContext(User user, PassengerProfile profile) {}
}
