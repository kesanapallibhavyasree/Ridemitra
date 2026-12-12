package com.ridemitra.backend.service;

import com.ridemitra.backend.dto.CreateRideRequestPayload;
import com.ridemitra.backend.dto.DriverAvailableRequestResponse;
import com.ridemitra.backend.dto.DriverBookingSummaryResponse;
import com.ridemitra.backend.dto.PagedResponse;
import com.ridemitra.backend.dto.RefundResponse;
import com.ridemitra.backend.dto.RideMatchItemResponse;
import com.ridemitra.backend.dto.RideMatchRequest;
import com.ridemitra.backend.dto.RideRequestCancellationResponse;
import com.ridemitra.backend.dto.RideRequestResponse;
import com.ridemitra.backend.entity.Booking;
import com.ridemitra.backend.entity.DriverProfile;
import com.ridemitra.backend.entity.Payment;
import com.ridemitra.backend.entity.Refund;
import com.ridemitra.backend.entity.Ride;
import com.ridemitra.backend.entity.RideRequest;
import com.ridemitra.backend.entity.RideRequestRejection;
import com.ridemitra.backend.entity.User;
import com.ridemitra.backend.entity.Vehicle;
import com.ridemitra.backend.entity.enums.DriverVerificationStatus;
import com.ridemitra.backend.entity.enums.PaymentStatus;
import com.ridemitra.backend.entity.enums.RefundStatus;
import com.ridemitra.backend.entity.enums.RideOptionType;
import com.ridemitra.backend.entity.enums.RideRequestStatus;
import com.ridemitra.backend.entity.enums.RideStatus;
import com.ridemitra.backend.entity.enums.UserStatus;
import com.ridemitra.backend.exception.InvalidRequestException;
import com.ridemitra.backend.exception.ResourceNotFoundException;
import com.ridemitra.backend.repository.BookingRepository;
import com.ridemitra.backend.repository.DriverProfileRepository;
import com.ridemitra.backend.repository.PaymentRepository;
import com.ridemitra.backend.repository.RefundRepository;
import com.ridemitra.backend.repository.RideRepository;
import com.ridemitra.backend.repository.RideRequestRejectionRepository;
import com.ridemitra.backend.repository.RideRequestRepository;
import com.ridemitra.backend.repository.VehicleRepository;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Orchestrates Path 2 on-demand airport {@link RideRequest} lifecycle:
 * creation with authoritative pricing (2/3-way shared split or SOLO10),
 * 10% advance capture via {@link PaymentService}, driver eligibility & scoring via {@link RideMatchingScorer},
 * single-driver transactional acceptance with pessimistic locking, and deadline timeout full refunds.
 */
@Service
public class RideRequestService {

    public static final long PAYMENT_DEADLINE_MINUTES = 10L;
    private static final int MAX_PAGE_SIZE = 100;
    private static final ZoneId AIRPORT_ZONE = ZoneId.of("Asia/Kolkata");

    private static final BigDecimal BASE_AIRPORT_FLAG_DOWN = new BigDecimal("100.00");
    private static final BigDecimal RATE_PER_KM = new BigDecimal("16.50");
    private static final BigDecimal RATE_PER_MINUTE = new BigDecimal("2.00");
    private static final Map<String, BigDecimal> AIRPORT_TOLLS = Map.of(
            "DEL", new BigDecimal("120.00"),
            "BOM", new BigDecimal("140.00"),
            "BLR", new BigDecimal("130.00"),
            "HYD", new BigDecimal("110.00"),
            "CCU", new BigDecimal("100.00"),
            "MAA", new BigDecimal("110.00")
    );
    private static final BigDecimal DEFAULT_TOLL = new BigDecimal("120.00");

    private final BookingService bookingService;
    private final BookingPricingService bookingPricingService;
    private final DriverIdentityResolver driverIdentityResolver;
    private final DriverVerificationService driverVerificationService;
    private final RideMatchingScorer rideMatchingScorer;
    private final RideRequestRepository rideRequestRepository;
    private final RideRequestRejectionRepository rejectionRepository;
    private final DriverProfileRepository driverProfileRepository;
    private final VehicleRepository vehicleRepository;
    private final RideRepository rideRepository;
    private final BookingRepository bookingRepository;
    private final PaymentRepository paymentRepository;
    private final RefundRepository refundRepository;
    private final PaymentGatewayClient paymentGatewayClient;
    private final long allocationTimeoutMinutes;

    public RideRequestService(
            BookingService bookingService,
            BookingPricingService bookingPricingService,
            DriverIdentityResolver driverIdentityResolver,
            DriverVerificationService driverVerificationService,
            RideMatchingScorer rideMatchingScorer,
            RideRequestRepository rideRequestRepository,
            RideRequestRejectionRepository rejectionRepository,
            DriverProfileRepository driverProfileRepository,
            VehicleRepository vehicleRepository,
            RideRepository rideRepository,
            BookingRepository bookingRepository,
            PaymentRepository paymentRepository,
            RefundRepository refundRepository,
            PaymentGatewayClient paymentGatewayClient,
            long allocationTimeoutMinutes
    ) {
        this.bookingService = bookingService;
        this.bookingPricingService = bookingPricingService;
        this.driverIdentityResolver = driverIdentityResolver;
        this.driverVerificationService = driverVerificationService;
        this.rideMatchingScorer = rideMatchingScorer;
        this.rideRequestRepository = rideRequestRepository;
        this.rejectionRepository = rejectionRepository;
        this.driverProfileRepository = driverProfileRepository;
        this.vehicleRepository = vehicleRepository;
        this.rideRepository = rideRepository;
        this.bookingRepository = bookingRepository;
        this.paymentRepository = paymentRepository;
        this.refundRepository = refundRepository;
        this.paymentGatewayClient = paymentGatewayClient;
        this.allocationTimeoutMinutes = Math.max(5L, allocationTimeoutMinutes);
    }

    @Autowired
    public RideRequestService(
            BookingService bookingService,
            BookingPricingService bookingPricingService,
            DriverIdentityResolver driverIdentityResolver,
            DriverVerificationService driverVerificationService,
            RideMatchingScorer rideMatchingScorer,
            ObjectProvider<RideRequestRepository> rideRequestRepositoryProvider,
            ObjectProvider<RideRequestRejectionRepository> rejectionRepositoryProvider,
            DriverProfileRepository driverProfileRepository,
            VehicleRepository vehicleRepository,
            RideRepository rideRepository,
            BookingRepository bookingRepository,
            PaymentRepository paymentRepository,
            RefundRepository refundRepository,
            PaymentGatewayClient paymentGatewayClient,
            @Value("${app.ride-request.allocation-timeout-minutes:30}") long allocationTimeoutMinutes
    ) {
        this(
                bookingService,
                bookingPricingService,
                driverIdentityResolver,
                driverVerificationService,
                rideMatchingScorer,
                rideRequestRepositoryProvider.getIfAvailable(),
                rejectionRepositoryProvider.getIfAvailable(),
                driverProfileRepository,
                vehicleRepository,
                rideRepository,
                bookingRepository,
                paymentRepository,
                refundRepository,
                paymentGatewayClient,
                allocationTimeoutMinutes
        );
    }

    @Transactional
    public RideRequestResponse createRideRequest(String passengerEmail, CreateRideRequestPayload payload) {
        BookingService.PassengerContext passenger = bookingService.resolveActivePassenger(passengerEmail);
        String idempotencyKey = payload.idempotencyKey().trim();

        Optional<RideRequest> existingByKey = rideRequestRepository.findByIdempotencyKeyWithDetails(idempotencyKey);
        if (existingByKey.isPresent()) {
            RideRequest existing = existingByKey.get();
            if (!existing.getPassengerProfile().getId().equals(passenger.profile().getId())) {
                throw new AccessDeniedException("Idempotency key belongs to another passenger.");
            }
            return RideRequestResponse.from(existing);
        }

        Instant now = Instant.now();
        if (!payload.departureTime().isAfter(now)) {
            throw new InvalidRequestException("Departure time must be in the future.");
        }

        String airportCode = payload.sourceAirportCode().trim().toUpperCase(Locale.ROOT);
        String terminal = payload.pickupTerminal().trim();
        String pillar = payload.pickupPillar() != null && !payload.pickupPillar().isBlank()
                ? payload.pickupPillar().trim()
                : null;
        String airportName = payload.sourceAirportName() != null && !payload.sourceAirportName().isBlank()
                ? payload.sourceAirportName().trim()
                : airportCode + " Airport";

        BigDecimal distanceKm = payload.estimatedDistanceKm() != null
                ? payload.estimatedDistanceKm().setScale(2, RoundingMode.HALF_UP)
                : new BigDecimal("15.00");
        int durationMinutes = payload.estimatedDurationMinutes() != null
                ? payload.estimatedDurationMinutes()
                : Math.max(15, distanceKm.multiply(new BigDecimal("2")).intValue());

        RequestPricing pricing = calculateAuthoritativePricing(
                airportCode,
                distanceKm,
                durationMinutes,
                payload.rideOptionType(),
                payload.requestedSeats(),
                payload.sharingPassengerCount()
        );

        String requestReference = "REQ-RM-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase(Locale.ROOT);
        Instant paymentExpiresAt = now.plus(PAYMENT_DEADLINE_MINUTES, ChronoUnit.MINUTES);

        RideRequest rideRequest = new RideRequest(
                requestReference,
                idempotencyKey,
                passenger.profile(),
                airportCode,
                airportName,
                terminal,
                pillar,
                payload.destinationName().trim(),
                payload.destinationLocality().trim(),
                payload.destinationLatitude(),
                payload.destinationLongitude(),
                distanceKm,
                durationMinutes,
                payload.departureTime(),
                payload.rideOptionType(),
                payload.requestedSeats(),
                pricing.sharingPassengerCount(),
                payload.requiredLuggageBags(),
                pricing.unitFare(),
                pricing.originalAmount(),
                pricing.discountCode(),
                pricing.discountPercent(),
                pricing.discountAmount(),
                pricing.finalAmount(),
                pricing.advanceAmount(),
                pricing.remainingAmount(),
                paymentExpiresAt,
                payload.notes() != null && !payload.notes().isBlank() ? payload.notes().trim() : null
        );

        RideRequest saved = rideRequestRepository.save(rideRequest);
        return RideRequestResponse.from(saved != null ? saved : rideRequest);
    }

    @Transactional(readOnly = true)
    public PagedResponse<RideRequestResponse> listPassengerRequests(
            String passengerEmail,
            RideRequestStatus status,
            int page,
            int size
    ) {
        BookingService.PassengerContext passenger = bookingService.resolveActivePassenger(passengerEmail);
        Pageable pageable = buildPageable(page, size);
        Page<RideRequest> requests = rideRequestRepository.findPassengerRequestsFiltered(
                passenger.profile().getId(),
                status,
                pageable
        );
        return PagedResponse.from(requests, RideRequestResponse::from);
    }

    @Transactional(readOnly = true)
    public RideRequestResponse getPassengerRequest(String passengerEmail, Long requestId) {
        BookingService.PassengerContext passenger = bookingService.resolveActivePassenger(passengerEmail);
        RideRequest req = findRequestOrThrow(requestId);
        if (!req.getPassengerProfile().getId().equals(passenger.profile().getId())) {
            throw new AccessDeniedException("You do not have permission to access another passenger's ride request.");
        }
        return RideRequestResponse.from(req);
    }

    @Transactional(readOnly = true)
    public RefundResponse getRefundForPassengerRequest(String passengerEmail, Long requestId) {
        BookingService.PassengerContext passenger = bookingService.resolveActivePassenger(passengerEmail);
        RideRequest req = findRequestOrThrow(requestId);
        if (!req.getPassengerProfile().getId().equals(passenger.profile().getId())) {
            throw new AccessDeniedException("You do not have permission to view refunds for another passenger's ride request.");
        }
        Refund refund = refundRepository.findByRideRequestIdWithDetails(requestId)
                .orElseThrow(() -> new ResourceNotFoundException("No refund record found for ride request ID: " + requestId));
        return RefundResponse.from(refund);
    }

    /**
     * Evaluates and ranks all active, approved drivers eligible to fulfill the given {@link RideRequest}
     * using {@link RideMatchingScorer} across capacity, luggage, airport, destination, and time compatibility.
     */
    @Transactional(readOnly = true)
    public List<RankedEligibleDriver> findEligibleDriversForRequest(Long requestId) {
        RideRequest req = findRequestOrThrow(requestId);
        Instant now = Instant.now();
        if (!req.getStatus().isAwaitingDriver() || !req.isAdvancePaid() || req.isAllocationExpired(now) || !req.getDepartureTime().isAfter(now)) {
            return List.of();
        }

        LocalDate today = LocalDate.now(AIRPORT_ZONE);
        List<DriverProfile> approvedDrivers = driverProfileRepository.findAllByVerificationStatus(DriverVerificationStatus.APPROVED);
        if (approvedDrivers.isEmpty()) {
            return List.of();
        }
        List<Long> driverIds = approvedDrivers.stream().map(DriverProfile::getId).toList();
        Map<Long, Vehicle> vehiclesByDriver = vehicleRepository.findAllByDriverProfileIdIn(driverIds).stream()
                .collect(Collectors.toMap(v -> v.getDriverProfile().getId(), v -> v, (a, b) -> a));

        List<RankedEligibleDriver> ranked = new ArrayList<>();
        for (DriverProfile driver : approvedDrivers) {
            Vehicle vehicle = vehiclesByDriver.get(driver.getId());
            DriverEvaluation eval = evaluateDriverForRequest(driver, vehicle, req, now, today);
            if (eval != null) {
                ranked.add(new RankedEligibleDriver(driver, vehicle, eval.score(), eval.qualityLabel(), eval.reasons()));
            }
        }
        ranked.sort(Comparator.comparingDouble(RankedEligibleDriver::score).reversed()
                .thenComparing(d -> d.driverProfile().isAvailable(), Comparator.reverseOrder())
                .thenComparing(d -> d.driverProfile().getId()));
        return ranked;
    }

    @Transactional(readOnly = true)
    public List<DriverAvailableRequestResponse> listAvailableRequestsForDriver(String driverEmail) {
        DriverIdentityResolver.DriverAccountContext driverCtx =
                driverIdentityResolver.resolveAuthenticatedDriver(driverEmail);
        DriverProfile driver = driverCtx.profile();
        LocalDate today = LocalDate.now(AIRPORT_ZONE);

        Vehicle vehicle = vehicleRepository.findByDriverProfileId(driver.getId()).orElse(null);
        var verification = driverVerificationService.evaluateVerification(driverCtx.user(), driver, vehicle, today);
        if (!verification.canAcceptRides()) {
            return List.of();
        }

        Instant now = Instant.now();
        List<RideRequest> openRequests = rideRequestRepository.findAllOpenPaidRequests(RideRequestStatus.DRIVER_ALLOCATION_PENDING, now);
        if (openRequests.isEmpty()) {
            return List.of();
        }

        Set<Long> rejectedIds = new HashSet<>(rejectionRepository.findRejectedRequestIdsByDriverProfileId(driver.getId()));
        List<Ride> driverActiveRides = rideRepository.findAllByDriverProfileIdAndStatusIn(
                driver.getId(),
                List.of(RideStatus.SCHEDULED, RideStatus.FULL, RideStatus.IN_PROGRESS)
        );

        List<DriverAvailableRequestResponse> result = new ArrayList<>();
        for (RideRequest req : openRequests) {
            if (rejectedIds.contains(req.getId())) {
                continue;
            }
            DriverEvaluation eval = evaluateDriverWithRides(driverCtx.user(), driver, vehicle, driverActiveRides, req, now, today);
            if (eval != null) {
                result.add(DriverAvailableRequestResponse.from(req, eval.score(), eval.qualityLabel(), eval.reasons()));
            }
        }
        result.sort(Comparator.comparingDouble(DriverAvailableRequestResponse::matchScore).reversed()
                .thenComparing(DriverAvailableRequestResponse::departureTime));
        return result;
    }

    @Transactional
    public DriverBookingSummaryResponse acceptRideRequest(String driverEmail, Long requestId) {
        DriverIdentityResolver.DriverAccountContext driverCtx =
                driverIdentityResolver.resolveAuthenticatedDriver(driverEmail);
        driverVerificationService.assertDriverEligibleForRides(driverEmail);

        DriverProfile driver = driverCtx.profile();
        Vehicle vehicle = vehicleRepository.findByDriverProfileId(driver.getId())
                .orElseThrow(() -> new InvalidRequestException("Registered vehicle is required to accept ride requests."));

        // Acquire PESSIMISTIC_WRITE lock on RideRequest so concurrent accepts cannot double-allocate
        RideRequest req = rideRequestRepository.findByIdForUpdate(requestId)
                .orElseThrow(() -> new ResourceNotFoundException("Ride request not found with ID: " + requestId));

        Instant now = Instant.now();
        if (req.getStatus() == RideRequestStatus.ASSIGNED) {
            throw new InvalidRequestException("Ride request has already been accepted by another driver.");
        }
        if (req.getStatus().isTerminal()) {
            throw new InvalidRequestException("Ride request is already in terminal status: " + req.getStatus() + ".");
        }
        if (!req.isAdvancePaid()) {
            throw new InvalidRequestException("Passenger 10% advance payment has not been captured yet.");
        }
        if (req.isAllocationExpired(now)) {
            throw new InvalidRequestException("Ride request allocation window has expired.");
        }
        if (!req.getDepartureTime().isAfter(now)) {
            throw new InvalidRequestException("Cannot accept a ride request whose departure time has passed.");
        }
        if (rejectionRepository.existsByRideRequestIdAndDriverProfileId(req.getId(), driver.getId())) {
            throw new InvalidRequestException("You previously declined this ride request.");
        }

        List<Ride> driverActiveRides = rideRepository.findAllByDriverProfileIdAndStatusIn(
                driver.getId(),
                List.of(RideStatus.SCHEDULED, RideStatus.FULL, RideStatus.IN_PROGRESS)
        );
        LocalDate today = LocalDate.now(AIRPORT_ZONE);
        DriverEvaluation eval = evaluateDriverWithRides(driverCtx.user(), driver, vehicle, driverActiveRides, req, now, today);
        if (eval == null) {
            throw new InvalidRequestException(
                    "Your vehicle capacity, luggage limit, or schedule conflicts with this passenger request."
            );
        }

        int maxSeats = vehicle.getAllowedRideMitraCapacity();
        int seatsToReserve = req.getRideOptionType() == RideOptionType.SOLO_RIDE
                ? maxSeats
                : req.getRequestedSeats();
        BigDecimal rideUnitFare = req.getUnitFare().compareTo(BigDecimal.ONE) >= 0
                ? req.getUnitFare()
                : BigDecimal.ONE;

        Ride ride = new Ride(
                driver,
                vehicle,
                req.getSourceAirportCode(),
                req.getSourceAirportName(),
                req.getPickupTerminal(),
                req.getPickupPillar(),
                req.getDestinationName(),
                req.getDestinationLocality(),
                req.getDepartureTime(),
                maxSeats,
                vehicle.getLuggageCapacityBags(),
                rideUnitFare,
                "Allocated from passenger request " + req.getRequestReference()
        );
        ride.setDestinationLatitude(req.getDestinationLatitude());
        ride.setDestinationLongitude(req.getDestinationLongitude());
        ride.setEstimatedDistanceKm(req.getEstimatedDistanceKm());
        ride.setEstimatedDurationMinutes(req.getEstimatedDurationMinutes());
        ride.reserveCapacity(seatsToReserve, req.getRequiredLuggageBags());
        Ride savedRide = rideRepository.saveAndFlush(ride);

        String bookingReference = "BK-RM-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase(Locale.ROOT);
        String conversionIdemKey = "req-conv-" + req.getId();
        Booking booking = new Booking(
                bookingReference,
                conversionIdemKey,
                savedRide,
                req.getPassengerProfile(),
                req.getRideOptionType(),
                req.getRequestedSeats(),
                seatsToReserve,
                req.getRequiredLuggageBags(),
                req.getUnitFare(),
                req.getOriginalAmount(),
                req.getDiscountCode(),
                req.getDiscountPercent(),
                req.getDiscountAmount(),
                req.getFinalAmount(),
                req.getAdvanceAmount(),
                req.getRemainingAmount(),
                req.getPaymentExpiresAt()
        );
        booking.recordPaidAmount(req.getPaidAmount());
        booking.confirm(now);
        Booking savedBooking = bookingRepository.saveAndFlush(booking);

        // Link captured advance payment onto the newly confirmed booking so all booking/payment views stay consistent
        Payment capturedAdvance = paymentRepository
                .findFirstByRideRequestIdAndStatusOrderByPaidAtDesc(req.getId(), PaymentStatus.CAPTURED)
                .orElse(null);
        if (capturedAdvance != null) {
            capturedAdvance.assignConvertedBooking(savedBooking);
            paymentRepository.save(capturedAdvance);
        }

        req.assignDriverAndBooking(driver, vehicle, savedRide, savedBooking, now);
        rideRequestRepository.save(req);

        return DriverBookingSummaryResponse.from(savedBooking);
    }

    @Transactional
    public void rejectRideRequest(String driverEmail, Long requestId, String reason) {
        DriverIdentityResolver.DriverAccountContext driverCtx =
                driverIdentityResolver.resolveAuthenticatedDriver(driverEmail);
        driverVerificationService.assertDriverEligibleForRides(driverEmail);
        DriverProfile driver = driverCtx.profile();

        RideRequest req = findRequestOrThrow(requestId);
        if (rejectionRepository.existsByRideRequestIdAndDriverProfileId(req.getId(), driver.getId())) {
            return;
        }
        String sanitizedReason = reason != null && !reason.isBlank()
                ? reason.trim()
                : "Declined by driver";
        rejectionRepository.save(new RideRequestRejection(req, driver, sanitizedReason, Instant.now()));
    }

    @Transactional
    public RideRequestCancellationResponse cancelRideRequestByPassenger(
            String passengerEmail,
            Long requestId,
            String rawReason
    ) {
        BookingService.PassengerContext passenger = bookingService.resolveActivePassenger(passengerEmail);
        RideRequest req = rideRequestRepository.findByIdForUpdate(requestId)
                .orElseThrow(() -> new ResourceNotFoundException("Ride request not found with ID: " + requestId));

        if (!req.getPassengerProfile().getId().equals(passenger.profile().getId())) {
            throw new AccessDeniedException("You do not have permission to cancel another passenger's ride request.");
        }
        if (req.getStatus() == RideRequestStatus.ASSIGNED) {
            String ref = req.getConvertedBooking() != null ? req.getConvertedBooking().getBookingReference() : "";
            throw new InvalidRequestException(
                    "A driver has already accepted this request (" + ref + "). Cancel the confirmed booking in My Rides."
            );
        }
        if (req.getStatus().isTerminal()) {
            throw new InvalidRequestException("Ride request is already in terminal status: " + req.getStatus() + ".");
        }
        if (refundRepository.existsByRideRequestId(req.getId())) {
            throw new InvalidRequestException("A cancellation refund record already exists for this ride request.");
        }

        String reason = rawReason != null ? rawReason.trim() : "";
        if (reason.length() < 10 || reason.length() > 255) {
            throw new InvalidRequestException("Cancellation reason must be between 10 and 255 characters.");
        }

        Instant now = Instant.now();
        req.cancel(reason, passenger.user().getId(), now);
        RideRequest savedReq = rideRequestRepository.save(req);

        BigDecimal paidAmount = savedReq.getPaidAmount() != null ? savedReq.getPaidAmount() : BigDecimal.ZERO;
        Duration timeBeforeDeparture = Duration.between(now, savedReq.getDepartureTime());
        boolean eligible5Pct = paidAmount.compareTo(BigDecimal.ZERO) > 0
                && timeBeforeDeparture.compareTo(BookingPricingService.REFUND_CUTOFF_BEFORE_DEPARTURE) > 0;

        BigDecimal refundAmount = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        BigDecimal refundPct = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        RefundStatus initialStatus = RefundStatus.NOT_APPLICABLE;

        if (eligible5Pct) {
            BigDecimal fivePct = savedReq.getFinalAmount()
                    .multiply(BookingPricingService.CANCELLATION_REFUND_RATIO)
                    .setScale(2, RoundingMode.HALF_UP);
            refundAmount = fivePct.min(paidAmount).setScale(2, RoundingMode.HALF_UP);
            if (refundAmount.compareTo(BigDecimal.ZERO) > 0) {
                refundPct = BookingPricingService.CANCELLATION_REFUND_PERCENT;
                initialStatus = RefundStatus.INITIATED;
            }
        }

        Payment capturedPayment = paymentRepository
                .findFirstByRideRequestIdAndStatusOrderByPaidAtDesc(savedReq.getId(), PaymentStatus.CAPTURED)
                .orElse(null);

        String refundRef = "RFD-RM-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase(Locale.ROOT);
        Refund refund = Refund.forRideRequest(
                refundRef,
                savedReq,
                capturedPayment,
                refundAmount,
                refundPct,
                initialStatus,
                reason
        );

        if (initialStatus == RefundStatus.INITIATED) {
            String gatewayPayId = capturedPayment != null ? capturedPayment.getGatewayPaymentId() : null;
            PaymentGatewayClient.GatewayRefundResult gwRes = paymentGatewayClient.initiateRefund(
                    gatewayPayId,
                    refundAmount,
                    refundRef
            );
            if (gwRes.success()) {
                refund.markProcessed(gwRes.gatewayRefundId(), now);
                if (capturedPayment != null) {
                    boolean partial = refundAmount.compareTo(capturedPayment.getAmount()) < 0;
                    capturedPayment.markRefunded(partial);
                    paymentRepository.save(capturedPayment);
                }
            } else {
                refund.markFailed(gwRes.failureReason());
            }
        }

        Refund savedRefund = refundRepository.save(refund);
        String msg = savedRefund.getStatus() == RefundStatus.NOT_APPLICABLE
                ? "Ride request cancelled before driver assignment. No refund applicable."
                : "Ride request cancelled before driver assignment and refund status is " + savedRefund.getStatus() + ".";

        return new RideRequestCancellationResponse(
                RideRequestResponse.from(savedReq),
                RefundResponse.from(savedRefund),
                msg
        );
    }

    /**
     * Scheduled enforcement of:
     * 1. Unpaid request payment deadline (10 minutes) -> EXPIRED_UNPAID.
     * 2. Paid allocation deadline (default 30 minutes) -> EXPIRED_NO_DRIVER + automatic 100% full advance refund.
     */
    @Transactional
    public int expireOverdueRideRequests() {
        Instant now = Instant.now();
        int expiredCount = 0;

        List<RideRequest> unpaid = rideRequestRepository.findExpiredUnpaidRequests(
                RideRequestStatus.DRIVER_ALLOCATION_PENDING, now
        );
        for (RideRequest req : unpaid) {
            RideRequest locked = rideRequestRepository.findByIdForUpdate(req.getId()).orElse(null);
            if (locked != null && locked.isPaymentExpired(now)) {
                locked.expireUnpaid("Advance payment deadline (10 minutes) expired.", now);
                rideRequestRepository.save(locked);
                expiredCount++;
            }
        }

        List<RideRequest> allocationTimedOut = rideRequestRepository.findExpiredAllocationRequests(
                RideRequestStatus.DRIVER_ALLOCATION_PENDING, now
        );
        for (RideRequest req : allocationTimedOut) {
            RideRequest locked = rideRequestRepository.findByIdForUpdate(req.getId()).orElse(null);
            if (locked != null && locked.isAllocationExpired(now)) {
                locked.expireNoDriver(
                        "No eligible driver accepted within allocation deadline; full advance refund initiated.",
                        now
                );
                rideRequestRepository.save(locked);

                BigDecimal paidAmount = locked.getPaidAmount() != null ? locked.getPaidAmount() : BigDecimal.ZERO;
                if (paidAmount.compareTo(BigDecimal.ZERO) > 0
                        && !refundRepository.existsByRideRequestId(locked.getId())) {
                    Payment capturedPayment = paymentRepository
                            .findFirstByRideRequestIdAndStatusOrderByPaidAtDesc(locked.getId(), PaymentStatus.CAPTURED)
                            .orElse(null);
                    String refundRef = "RFD-ALLOC-" + UUID.randomUUID().toString().replace("-", "").substring(0, 10).toUpperCase(Locale.ROOT);
                    Refund refund = Refund.forRideRequest(
                            refundRef,
                            locked,
                            capturedPayment,
                            paidAmount,
                            new BigDecimal("100.00"),
                            RefundStatus.INITIATED,
                            "Automatic 100% advance refund: no driver allocated within deadline."
                    );
                    String gwPayId = capturedPayment != null ? capturedPayment.getGatewayPaymentId() : null;
                    PaymentGatewayClient.GatewayRefundResult gwRes = paymentGatewayClient.initiateRefund(
                            gwPayId,
                            paidAmount,
                            refundRef
                    );
                    if (gwRes.success()) {
                        refund.markProcessed(gwRes.gatewayRefundId(), now);
                        if (capturedPayment != null) {
                            capturedPayment.markRefunded(false);
                            paymentRepository.save(capturedPayment);
                        }
                    } else {
                        refund.markFailed(gwRes.failureReason());
                    }
                    refundRepository.save(refund);
                }
                expiredCount++;
            }
        }
        return expiredCount;
    }

    public Instant computeAllocationDeadline(Instant departureTime, Instant referenceNow) {
        Instant now = referenceNow != null ? referenceNow : Instant.now();
        Instant defaultDeadline = now.plus(allocationTimeoutMinutes, ChronoUnit.MINUTES);
        if (departureTime != null && departureTime.isBefore(defaultDeadline)) {
            Instant floor = now.plusSeconds(60);
            return departureTime.isAfter(floor) ? departureTime : floor;
        }
        return defaultDeadline;
    }

    public RequestPricing calculateAuthoritativePricing(
            String airportCode,
            BigDecimal distanceKm,
            int durationMinutes,
            RideOptionType rideOptionType,
            int requestedSeats,
            Integer requestedSharingCount
    ) {
        BigDecimal toll = AIRPORT_TOLLS.getOrDefault(airportCode, DEFAULT_TOLL);
        BigDecimal distanceCharge = distanceKm.multiply(RATE_PER_KM).setScale(2, RoundingMode.HALF_UP);
        BigDecimal timeCharge = RATE_PER_MINUTE.multiply(BigDecimal.valueOf(durationMinutes)).setScale(2, RoundingMode.HALF_UP);
        BigDecimal fullTripFare = BASE_AIRPORT_FLAG_DOWN
                .add(distanceCharge)
                .add(timeCharge)
                .add(toll)
                .setScale(2, RoundingMode.HALF_UP);

        if (rideOptionType == RideOptionType.SOLO_RIDE) {
            BigDecimal discount = fullTripFare.multiply(BookingPricingService.SOLO_DISCOUNT_RATIO).setScale(2, RoundingMode.HALF_UP);
            BigDecimal finalAmt = fullTripFare.subtract(discount).setScale(2, RoundingMode.HALF_UP);
            BigDecimal advance = finalAmt.multiply(BookingPricingService.ADVANCE_RATIO).setScale(2, RoundingMode.HALF_UP);
            BigDecimal remaining = finalAmt.subtract(advance).setScale(2, RoundingMode.HALF_UP);
            return new RequestPricing(
                    1,
                    finalAmt,
                    fullTripFare,
                    BookingPricingService.SOLO_DISCOUNT_CODE,
                    BookingPricingService.SOLO_DISCOUNT_PERCENT,
                    discount,
                    finalAmt,
                    advance,
                    remaining
            );
        }

        int sharingCount;
        if (requestedSharingCount != null && requestedSharingCount == 3) {
            sharingCount = 3;
        } else if (requestedSeats >= 3) {
            sharingCount = 3;
        } else {
            sharingCount = 2;
        }

        BigDecimal perPerson = fullTripFare.divide(BigDecimal.valueOf(sharingCount), 2, RoundingMode.HALF_UP);
        BigDecimal finalAmt = requestedSeats >= sharingCount
                ? fullTripFare
                : perPerson.multiply(BigDecimal.valueOf(requestedSeats)).setScale(2, RoundingMode.HALF_UP);
        BigDecimal advance = finalAmt.multiply(BookingPricingService.ADVANCE_RATIO).setScale(2, RoundingMode.HALF_UP);
        BigDecimal remaining = finalAmt.subtract(advance).setScale(2, RoundingMode.HALF_UP);
        return new RequestPricing(
                sharingCount,
                perPerson,
                finalAmt,
                null,
                BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                finalAmt,
                advance,
                remaining
        );
    }

    private DriverEvaluation evaluateDriverForRequest(
            DriverProfile driver,
            Vehicle vehicle,
            RideRequest req,
            Instant now,
            LocalDate today
    ) {
        if (driver == null || driver.getUser() == null || vehicle == null) {
            return null;
        }
        var verification = driverVerificationService.evaluateVerification(driver.getUser(), driver, vehicle, today);
        if (!verification.canAcceptRides()) {
            return null;
        }
        if (rejectionRepository.existsByRideRequestIdAndDriverProfileId(req.getId(), driver.getId())) {
            return null;
        }
        List<Ride> activeRides = rideRepository.findAllByDriverProfileIdAndStatusIn(
                driver.getId(),
                List.of(RideStatus.SCHEDULED, RideStatus.FULL, RideStatus.IN_PROGRESS)
        );
        return evaluateDriverWithRides(driver.getUser(), driver, vehicle, activeRides, req, now, today);
    }

    private DriverEvaluation evaluateDriverWithRides(
            User driverUser,
            DriverProfile driver,
            Vehicle vehicle,
            List<Ride> activeRides,
            RideRequest req,
            Instant now,
            LocalDate today
    ) {
        if (driverUser.getStatus() != UserStatus.ACTIVE || vehicle == null) {
            return null;
        }
        if (vehicle.getAllowedRideMitraCapacity() < req.getRequestedSeats()) {
            return null;
        }
        if (vehicle.getLuggageCapacityBags() < req.getRequiredLuggageBags()) {
            return null;
        }

        RideMatchRequest syntheticMatchReq = new RideMatchRequest(
                req.getSourceAirportCode(),
                req.getPickupTerminal(),
                req.getPickupPillar(),
                null,
                null,
                req.getDestinationName(),
                req.getDestinationLocality(),
                req.getDestinationLatitude(),
                req.getDestinationLongitude(),
                req.getDepartureTime(),
                30,
                60,
                15.0,
                req.getRequestedSeats(),
                req.getRequiredLuggageBags(),
                req.getRideOptionType(),
                null,
                false,
                null,
                false,
                15
        );

        // Check schedule conflicts & existing route synergy
        for (Ride existing : activeRides) {
            long deltaMins = Math.abs(Duration.between(req.getDepartureTime(), existing.getDepartureTime()).toMinutes());
            if (existing.getStatus() == RideStatus.IN_PROGRESS && deltaMins <= 120) {
                return null;
            }
            if ((existing.getStatus() == RideStatus.SCHEDULED || existing.getStatus() == RideStatus.FULL) && deltaMins <= 60) {
                boolean sameAirport = req.getSourceAirportCode().equalsIgnoreCase(existing.getSourceAirportCode());
                boolean compatibleDest = rideMatchingScorer.evaluateDestinationTextSimilarity(existing, syntheticMatchReq)
                        != RideMatchingScorer.TextMatchLevel.UNRELATED;
                boolean enoughCapacity = existing.getStatus() == RideStatus.SCHEDULED
                        && existing.getAvailableSeats() >= req.getRequestedSeats()
                        && existing.getAvailableLuggageBags() >= req.getRequiredLuggageBags()
                        && (req.getRideOptionType() != RideOptionType.SOLO_RIDE || existing.getReservedSeatsCount() == 0);
                if (!sameAirport || !compatibleDest || !enoughCapacity) {
                    return null;
                }
            }
        }

        BigDecimal candidateFare = req.getUnitFare().compareTo(BigDecimal.ONE) >= 0 ? req.getUnitFare() : BigDecimal.ONE;
        Ride syntheticRide = new Ride(
                driver,
                vehicle,
                req.getSourceAirportCode(),
                req.getSourceAirportName(),
                req.getPickupTerminal(),
                req.getPickupPillar(),
                req.getDestinationName(),
                req.getDestinationLocality(),
                req.getDepartureTime(),
                vehicle.getAllowedRideMitraCapacity(),
                vehicle.getLuggageCapacityBags(),
                candidateFare,
                null
        );
        List<String> extraNotes = new ArrayList<>();
        if (driver.isAvailable()) {
            extraNotes.add("Driver currently online & ready for dispatch");
        }
        RideMatchItemResponse scored = rideMatchingScorer.scoreCandidate(
                syntheticRide,
                syntheticMatchReq,
                0.0,
                0.0,
                15.0,
                30,
                60,
                candidateFare,
                candidateFare,
                false,
                extraNotes
        );
        return new DriverEvaluation(scored.matchScore(), scored.qualityLabel(), scored.matchReasons());
    }

    public RideRequest findRequestOrThrow(Long requestId) {
        if (requestId == null || requestId <= 0) {
            throw new InvalidRequestException("Valid Ride Request ID is required.");
        }
        return rideRequestRepository.findByIdWithDetails(requestId)
                .orElseThrow(() -> new ResourceNotFoundException("Ride request not found with ID: " + requestId));
    }

    private Pageable buildPageable(int page, int size) {
        if (page < 0 || size < 1 || size > MAX_PAGE_SIZE) {
            throw new InvalidRequestException("Invalid pagination parameters.");
        }
        return PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt", "id"));
    }

    public record RequestPricing(
            int sharingPassengerCount,
            BigDecimal unitFare,
            BigDecimal originalAmount,
            String discountCode,
            BigDecimal discountPercent,
            BigDecimal discountAmount,
            BigDecimal finalAmount,
            BigDecimal advanceAmount,
            BigDecimal remainingAmount
    ) {}

    public record RankedEligibleDriver(
            DriverProfile driverProfile,
            Vehicle vehicle,
            double score,
            String qualityLabel,
            List<String> reasons
    ) {}

    private record DriverEvaluation(double score, String qualityLabel, List<String> reasons) {}
}
