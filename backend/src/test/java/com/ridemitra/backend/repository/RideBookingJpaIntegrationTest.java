package com.ridemitra.backend.repository;

import com.ridemitra.backend.dto.BookingResponse;
import com.ridemitra.backend.dto.CancelRideRequest;
import com.ridemitra.backend.dto.CreateBookingRequest;
import com.ridemitra.backend.dto.InitiatePaymentRequest;
import com.ridemitra.backend.dto.PaymentResponse;
import com.ridemitra.backend.dto.VerifyPaymentRequest;
import com.ridemitra.backend.entity.Booking;
import com.ridemitra.backend.entity.DriverProfile;
import com.ridemitra.backend.entity.PassengerProfile;
import com.ridemitra.backend.entity.Refund;
import com.ridemitra.backend.entity.Ride;
import com.ridemitra.backend.entity.User;
import com.ridemitra.backend.entity.Vehicle;
import com.ridemitra.backend.entity.enums.BookingStatus;
import com.ridemitra.backend.entity.enums.DriverVerificationStatus;
import com.ridemitra.backend.entity.enums.PaymentType;
import com.ridemitra.backend.entity.enums.RefundStatus;
import com.ridemitra.backend.entity.enums.RideOptionType;
import com.ridemitra.backend.entity.enums.RideStatus;
import com.ridemitra.backend.entity.enums.UserRole;
import com.ridemitra.backend.entity.enums.UserStatus;
import com.ridemitra.backend.entity.enums.VehicleCategory;
import com.ridemitra.backend.exception.InvalidRequestException;
import com.ridemitra.backend.service.BookingExpiryScheduler;
import com.ridemitra.backend.service.BookingService;
import com.ridemitra.backend.service.DriverRideService;
import com.ridemitra.backend.service.PaymentService;
import com.ridemitra.backend.service.SandboxPaymentGatewayClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.test.util.ReflectionTestUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Isolated H2 (MySQL-mode) JPA integration test verifying real Hibernate DDL,
 * JPQL ride discovery/matching queries, optimistic locking, and concurrent booking safety.
 */
@SpringBootTest
@ActiveProfiles("jpa-test")
class RideBookingJpaIntegrationTest {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PassengerProfileRepository passengerProfileRepository;

    @Autowired
    private DriverProfileRepository driverProfileRepository;

    @Autowired
    private VehicleRepository vehicleRepository;

    @Autowired
    private RideRepository rideRepository;

    @Autowired
    private BookingRepository bookingRepository;

    @Autowired
    private PaymentRepository paymentRepository;

    @Autowired
    private RefundRepository refundRepository;

    @Autowired
    private RideRequestRepository rideRequestRepository;

    @Autowired
    private RideRequestRejectionRepository rideRequestRejectionRepository;

    @Autowired
    private RefreshTokenRepository refreshTokenRepository;

    @Autowired
    private BookingService bookingService;

    @Autowired
    private BookingExpiryScheduler bookingExpiryScheduler;

    @Autowired
    private PaymentService paymentService;

    @Autowired
    private DriverRideService driverRideService;

    @Value("${app.payment.sandbox.hmac-secret:ridemitra-sandbox-hmac-dev-key}")
    private String sandboxSecret;

    private Ride scheduledRide;
    private String passenger1Email;
    private String passenger2Email;

    @BeforeEach
    void setUp() {
        rideRequestRejectionRepository.deleteAll();
        refundRepository.deleteAll();
        paymentRepository.deleteAll();
        rideRequestRepository.deleteAll();
        bookingRepository.deleteAll();
        rideRepository.deleteAll();
        vehicleRepository.deleteAll();
        driverProfileRepository.deleteAll();
        passengerProfileRepository.deleteAll();
        refreshTokenRepository.deleteAll();
        userRepository.deleteAll();

        User driverUser = userRepository.save(new User(
                "Driver One", "driver.jpa@test.com", "+919800000101", "hash", UserRole.DRIVER, UserStatus.ACTIVE
        ));
        DriverProfile driverProfile = new DriverProfile(driverUser, "DL0120200009001", LocalDate.now().plusYears(3));
        driverProfile.approve("Verified", Instant.now());
        driverProfile = driverProfileRepository.save(driverProfile);

        Vehicle vehicle = vehicleRepository.save(new Vehicle(
                driverProfile, "DL01JPA100", "Maruti", "Dzire", 2023, VehicleCategory.SEDAN,
                4, 3, "RC-JPA-1", "INS-JPA-1", LocalDate.now().plusMonths(6), LocalDate.now().plusMonths(6)
        ));

        scheduledRide = rideRepository.save(new Ride(
                driverProfile, vehicle, "DEL", "IGI Airport", "Terminal 3", "Pillar 14B",
                "DLF Cyber City", "Gurugram", Instant.now().plus(3, ChronoUnit.HOURS),
                1, 2, new BigDecimal("500.00"), "1 seat left"
        ));

        // Add a COMPLETED ride that must be excluded from searchEligibleRides
        Ride completedRide = new Ride(
                driverProfile, vehicle, "DEL", "IGI Airport", "Terminal 3", "Pillar 2",
                "DLF Cyber City", "Gurugram", Instant.now().plus(4, ChronoUnit.HOURS),
                2, 2, new BigDecimal("480.00"), null
        );
        completedRide.startRide(Instant.now());
        completedRide.completeRide(Instant.now());
        rideRepository.save(completedRide);

        passenger1Email = "p1.jpa@test.com";
        User p1 = userRepository.save(new User("Passenger 1", passenger1Email, "+919800000102", "hash", UserRole.PASSENGER, UserStatus.ACTIVE));
        passengerProfileRepository.save(new PassengerProfile(p1));

        passenger2Email = "p2.jpa@test.com";
        User p2 = userRepository.save(new User("Passenger 2", passenger2Email, "+919800000103", "hash", UserRole.PASSENGER, UserStatus.ACTIVE));
        passengerProfileRepository.save(new PassengerProfile(p2));
    }

    @Test
    void jpqlSearchAndMatchQueriesReturnOnlyEligibleScheduledRides() {
        Page<Ride> searchPage = rideRepository.searchEligibleRides(
                RideStatus.SCHEDULED,
                1,
                Instant.now(),
                null,
                UserStatus.ACTIVE,
                DriverVerificationStatus.APPROVED,
                LocalDate.now(),
                true,
                "DEL",
                true,
                "%cyber%",
                VehicleCategory.SEDAN,
                new BigDecimal("600.00"),
                PageRequest.of(0, 10)
        );

        assertEquals(1, searchPage.getTotalElements());
        assertEquals(scheduledRide.getId(), searchPage.getContent().getFirst().getId());

        List<Ride> matchCandidates = rideRepository.findMatchCandidates(
                RideStatus.SCHEDULED,
                "DEL",
                1,
                1,
                Instant.now(),
                Instant.now().plus(6, ChronoUnit.HOURS),
                UserStatus.ACTIVE,
                DriverVerificationStatus.APPROVED,
                LocalDate.now()
        );
        assertEquals(1, matchCandidates.size());
        assertEquals(scheduledRide.getId(), matchCandidates.getFirst().getId());
    }

    @Test
    void optimisticLockingDetectsStaleRideUpdates() {
        Ride firstCopy = rideRepository.findById(scheduledRide.getId()).orElseThrow();
        Ride secondCopy = rideRepository.findById(scheduledRide.getId()).orElseThrow();

        firstCopy.setPickupPillar("Pillar 9A");
        rideRepository.saveAndFlush(firstCopy);

        secondCopy.setPickupPillar("Pillar 10B");
        assertThrows(ObjectOptimisticLockingFailureException.class, () -> rideRepository.saveAndFlush(secondCopy));
    }

    @Test
    void concurrentBookingsOnLastSeatAllowOnlyOneReservationAndNeverGoNegative() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        Callable<Boolean> task1 = () -> {
            ready.countDown();
            start.await(5, TimeUnit.SECONDS);
            BookingResponse resp = bookingService.createBooking(
                    passenger1Email,
                    new CreateBookingRequest(scheduledRide.getId(), 1, 1, RideOptionType.SHARED_POOL, "concurrent-key-1")
            );
            return resp != null;
        };

        Callable<Boolean> task2 = () -> {
            ready.countDown();
            start.await(5, TimeUnit.SECONDS);
            BookingResponse resp = bookingService.createBooking(
                    passenger2Email,
                    new CreateBookingRequest(scheduledRide.getId(), 1, 1, RideOptionType.SHARED_POOL, "concurrent-key-2")
            );
            return resp != null;
        };

        List<Future<Boolean>> futures = new ArrayList<>();
        futures.add(pool.submit(task1));
        futures.add(pool.submit(task2));

        assertTrue(ready.await(5, TimeUnit.SECONDS));
        start.countDown();

        int successes = 0;
        int failures = 0;
        for (Future<Boolean> future : futures) {
            try {
                if (Boolean.TRUE.equals(future.get(10, TimeUnit.SECONDS))) {
                    successes++;
                }
            } catch (Exception ex) {
                failures++;
            }
        }
        pool.shutdownNow();

        assertEquals(1, successes, "Only one concurrent booking should succeed for the last remaining seat.");
        assertEquals(1, failures, "The second concurrent booking must fail cleanly.");

        Ride refreshedRide = rideRepository.findById(scheduledRide.getId()).orElseThrow();
        assertEquals(0, refreshedRide.getAvailableSeats());
        assertEquals(RideStatus.FULL, refreshedRide.getStatus());
        assertEquals(1, bookingRepository.count());
    }

    @Test
    void scheduledExpiryAndInitiatePaymentFallbackReleaseSeatsTransactionally() {
        BookingResponse created = bookingService.createBooking(
                passenger1Email,
                new CreateBookingRequest(scheduledRide.getId(), 1, 2, RideOptionType.SHARED_POOL, "jpa-exp-key-1")
        );
        Booking savedBooking = bookingRepository.findById(created.bookingId()).orElseThrow();
        ReflectionTestUtils.setField(savedBooking, "paymentExpiresAt", Instant.now().minus(1, ChronoUnit.MINUTES));
        bookingRepository.saveAndFlush(savedBooking);

        // 1. Scheduler expires overdue booking and releases seats + luggage
        bookingExpiryScheduler.expireOverdueBookings();
        Booking expired = bookingRepository.findById(created.bookingId()).orElseThrow();
        Ride afterScheduler = rideRepository.findById(scheduledRide.getId()).orElseThrow();
        assertEquals(BookingStatus.EXPIRED, expired.getStatus());
        assertEquals(1, afterScheduler.getAvailableSeats());
        assertEquals(2, afterScheduler.getAvailableLuggageBags());
        assertEquals(RideStatus.SCHEDULED, afterScheduler.getStatus());

        // 2. initiatePayment expiry fallback executes inside a real transaction without TransactionRequiredException
        BookingResponse second = bookingService.createBooking(
                passenger2Email,
                new CreateBookingRequest(scheduledRide.getId(), 1, 1, RideOptionType.SHARED_POOL, "jpa-exp-key-2")
        );
        Booking secondBooking = bookingRepository.findById(second.bookingId()).orElseThrow();
        ReflectionTestUtils.setField(secondBooking, "paymentExpiresAt", Instant.now().minus(1, ChronoUnit.MINUTES));
        bookingRepository.saveAndFlush(secondBooking);

        assertThrows(
                InvalidRequestException.class,
                () -> paymentService.initiatePayment(
                        passenger2Email,
                        new InitiatePaymentRequest(second.bookingId(), PaymentType.ADVANCE_DEPOSIT, "jpa-pay-exp-1")
                )
        );
        Booking expiredByFallback = bookingRepository.findById(second.bookingId()).orElseThrow();
        Ride afterFallback = rideRepository.findById(scheduledRide.getId()).orElseThrow();
        assertEquals(BookingStatus.EXPIRED, expiredByFallback.getStatus());
        assertEquals(1, afterFallback.getAvailableSeats());
        assertEquals(2, afterFallback.getAvailableLuggageBags());
    }

    @Test
    void concurrentExpiryAndPaymentVerificationNeverCorruptBookingOrSeats() throws Exception {
        BookingResponse created = bookingService.createBooking(
                passenger1Email,
                new CreateBookingRequest(scheduledRide.getId(), 1, 1, RideOptionType.SHARED_POOL, "jpa-race-key")
        );
        PaymentResponse initiated = paymentService.initiatePayment(
                passenger1Email,
                new InitiatePaymentRequest(created.bookingId(), PaymentType.ADVANCE_DEPOSIT, "jpa-race-pay")
        );

        Booking savedBooking = bookingRepository.findById(created.bookingId()).orElseThrow();
        ReflectionTestUtils.setField(savedBooking, "paymentExpiresAt", Instant.now().minus(1, ChronoUnit.SECONDS));
        bookingRepository.saveAndFlush(savedBooking);

        String gatewayPaymentId = "pay_race_123";
        String sig = SandboxPaymentGatewayClient.computeHmacSha256(
                initiated.gatewayOrderId() + "|" + gatewayPaymentId, sandboxSecret
        );

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        Callable<String> expireTask = () -> {
            ready.countDown();
            start.await(5, TimeUnit.SECONDS);
            bookingService.expireOverduePendingBookings();
            return "EXPIRE";
        };
        Callable<String> verifyTask = () -> {
            ready.countDown();
            start.await(5, TimeUnit.SECONDS);
            paymentService.verifyPayment(
                    passenger1Email,
                    new VerifyPaymentRequest(initiated.transactionReference(), initiated.gatewayOrderId(), gatewayPaymentId, sig)
            );
            return "VERIFY";
        };

        Future<String> f1 = pool.submit(expireTask);
        Future<String> f2 = pool.submit(verifyTask);
        assertTrue(ready.await(5, TimeUnit.SECONDS));
        start.countDown();
        try { f1.get(10, TimeUnit.SECONDS); } catch (Exception ignored) {}
        try { f2.get(10, TimeUnit.SECONDS); } catch (Exception ignored) {}
        pool.shutdownNow();

        Booking finalBooking = bookingRepository.findById(created.bookingId()).orElseThrow();
        Ride finalRide = rideRepository.findById(scheduledRide.getId()).orElseThrow();
        assertEquals(BookingStatus.EXPIRED, finalBooking.getStatus());
        assertEquals(1, finalRide.getAvailableSeats());
        assertEquals(2, finalRide.getAvailableLuggageBags());
    }

    @Test
    void driverCancelRideCascadesToConfirmedAndPendingBookingsAndBlocksFurtherPayments() {
        // Re-seed ride with 2 seats so one booking can be CONFIRMED and one PENDING_PAYMENT
        DriverProfile driver = driverProfileRepository.findAll().getFirst();
        Vehicle vehicle = vehicleRepository.findAll().getFirst();
        Ride twoSeatRide = rideRepository.save(new Ride(
                driver, vehicle, "DEL", "IGI Airport",
                "Terminal 3", "Pillar 10", "DLF Cyber City", "Gurugram",
                Instant.now().plus(2, ChronoUnit.HOURS), 2, 2, new BigDecimal("500.00"), null
        ));

        BookingResponse confirmedBk = bookingService.createBooking(
                passenger1Email,
                new CreateBookingRequest(twoSeatRide.getId(), 1, 1, RideOptionType.SHARED_POOL, "jpa-drv-conf")
        );
        PaymentResponse initiated = paymentService.initiatePayment(
                passenger1Email,
                new InitiatePaymentRequest(confirmedBk.bookingId(), PaymentType.ADVANCE_DEPOSIT, "jpa-drv-pay-1")
        );
        String sig = SandboxPaymentGatewayClient.computeHmacSha256(
                initiated.gatewayOrderId() + "|pay_drv_conf_1", sandboxSecret
        );
        paymentService.verifyPayment(
                passenger1Email,
                new VerifyPaymentRequest(initiated.transactionReference(), initiated.gatewayOrderId(), "pay_drv_conf_1", sig)
        );

        BookingResponse pendingBk = bookingService.createBooking(
                passenger2Email,
                new CreateBookingRequest(twoSeatRide.getId(), 1, 1, RideOptionType.SHARED_POOL, "jpa-drv-pend")
        );

        driverRideService.cancelRide(
                "driver.jpa@test.com",
                twoSeatRide.getId(),
                new CancelRideRequest("Driver medical emergency prior to pickup.")
        );

        Ride cancelledRide = rideRepository.findById(twoSeatRide.getId()).orElseThrow();
        assertEquals(RideStatus.CANCELLED, cancelledRide.getStatus());
        assertEquals(2, cancelledRide.getAvailableSeats());
        assertEquals(2, cancelledRide.getAvailableLuggageBags());

        assertEquals(BookingStatus.CANCELLED, bookingRepository.findById(confirmedBk.bookingId()).orElseThrow().getStatus());
        assertEquals(BookingStatus.CANCELLED, bookingRepository.findById(pendingBk.bookingId()).orElseThrow().getStatus());

        Refund refund = refundRepository.findByBookingIdWithDetails(confirmedBk.bookingId()).orElseThrow();
        assertEquals(RefundStatus.PROCESSED, refund.getStatus());
        assertEquals(new BigDecimal("50.00"), refund.getRefundAmount());
        assertEquals(new BigDecimal("100.00"), refund.getRefundPercentage());
        assertTrue(refundRepository.findByBookingIdWithDetails(pendingBk.bookingId()).isEmpty());

        assertThrows(
                InvalidRequestException.class,
                () -> paymentService.initiatePayment(
                        passenger2Email,
                        new InitiatePaymentRequest(pendingBk.bookingId(), PaymentType.ADVANCE_DEPOSIT, "jpa-drv-pay-2")
                )
        );
    }
}
