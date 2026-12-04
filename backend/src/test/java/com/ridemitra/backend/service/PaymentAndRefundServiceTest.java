package com.ridemitra.backend.service;

import com.ridemitra.backend.dto.BookingCancellationResponse;
import com.ridemitra.backend.dto.CancelBookingRequest;
import com.ridemitra.backend.dto.InitiatePaymentRequest;
import com.ridemitra.backend.dto.PaymentResponse;
import com.ridemitra.backend.dto.PaymentWebhookRequest;
import com.ridemitra.backend.dto.RefundResponse;
import com.ridemitra.backend.dto.VerifyPaymentRequest;
import com.ridemitra.backend.entity.AdminActivityLog;
import com.ridemitra.backend.entity.Booking;
import com.ridemitra.backend.entity.DriverProfile;
import com.ridemitra.backend.entity.PassengerProfile;
import com.ridemitra.backend.entity.Payment;
import com.ridemitra.backend.entity.Refund;
import com.ridemitra.backend.entity.Ride;
import com.ridemitra.backend.entity.User;
import com.ridemitra.backend.entity.Vehicle;
import com.ridemitra.backend.entity.enums.BookingStatus;
import com.ridemitra.backend.entity.enums.PaymentStatus;
import com.ridemitra.backend.entity.enums.PaymentType;
import com.ridemitra.backend.entity.enums.RefundStatus;
import com.ridemitra.backend.entity.enums.RideOptionType;
import com.ridemitra.backend.entity.enums.RideStatus;
import com.ridemitra.backend.entity.enums.UserRole;
import com.ridemitra.backend.entity.enums.UserStatus;
import com.ridemitra.backend.entity.enums.VehicleCategory;
import com.ridemitra.backend.exception.InvalidRequestException;
import com.ridemitra.backend.repository.AdminActivityLogRepository;
import com.ridemitra.backend.repository.BookingRepository;
import com.ridemitra.backend.repository.DriverProfileRepository;
import com.ridemitra.backend.repository.PassengerProfileRepository;
import com.ridemitra.backend.repository.PaymentRepository;
import com.ridemitra.backend.repository.RefundRepository;
import com.ridemitra.backend.repository.RideRepository;
import com.ridemitra.backend.repository.UserRepository;
import com.ridemitra.backend.repository.VehicleRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PaymentAndRefundServiceTest {

    private static final String SANDBOX_SECRET = "test-sandbox-secret";

    @Mock
    private UserRepository userRepository;

    @Mock
    private PassengerProfileRepository passengerProfileRepository;

    @Mock
    private DriverProfileRepository driverProfileRepository;

    @Mock
    private VehicleRepository vehicleRepository;

    @Mock
    private RideRepository rideRepository;

    @Mock
    private BookingRepository bookingRepository;

    @Mock
    private PaymentRepository paymentRepository;

    @Mock
    private RefundRepository refundRepository;

    @Mock
    private AdminActivityLogRepository adminActivityLogRepository;

    private PaymentService paymentService;
    private CancellationAndRefundService cancellationAndRefundService;
    private User passengerUser;
    private User adminUser;
    private Ride ride;
    private Booking booking;

    @BeforeEach
    void setUp() {
        DriverIdentityResolver driverResolver = new DriverIdentityResolver(userRepository, driverProfileRepository);
        DriverVerificationService verificationService = new DriverVerificationService(driverResolver, vehicleRepository);
        AdminIdentityResolver adminResolver = new AdminIdentityResolver(userRepository);
        AdminActivityService activityService = new AdminActivityService(adminActivityLogRepository, adminResolver);
        BookingPricingService pricingService = new BookingPricingService();
        BookingService bookingService = new BookingService(
                userRepository, passengerProfileRepository, rideRepository, bookingRepository,
                verificationService, driverResolver, adminResolver, pricingService
        );
        SandboxPaymentGatewayClient gateway = new SandboxPaymentGatewayClient(SANDBOX_SECRET);

        paymentService = new PaymentService(
                bookingService, bookingRepository, paymentRepository, refundRepository, rideRepository, gateway, adminResolver
        );
        cancellationAndRefundService = new CancellationAndRefundService(
                bookingService, pricingService, bookingRepository, rideRepository, paymentRepository,
                refundRepository, gateway, adminResolver, activityService
        );

        passengerUser = new User("Sneha", "passenger@test.com", "+919870000001", "h", UserRole.PASSENGER, UserStatus.ACTIVE);
        ReflectionTestUtils.setField(passengerUser, "id", 1L);
        PassengerProfile passengerProfile = new PassengerProfile(passengerUser);
        ReflectionTestUtils.setField(passengerProfile, "id", 10L);

        adminUser = new User("Admin", "admin@test.com", "+919870000099", "h", UserRole.ADMIN, UserStatus.ACTIVE);
        ReflectionTestUtils.setField(adminUser, "id", 99L);

        User driverUser = new User("Suresh", "driver@test.com", "+919870000002", "h", UserRole.DRIVER, UserStatus.ACTIVE);
        ReflectionTestUtils.setField(driverUser, "id", 2L);
        DriverProfile driverProfile = new DriverProfile(driverUser, "DL0120200001234", LocalDate.now().plusYears(3));
        ReflectionTestUtils.setField(driverProfile, "id", 20L);
        Vehicle vehicle = new Vehicle(
                driverProfile, "DL01AB1234", "Maruti", "Dzire", 2023, VehicleCategory.SEDAN,
                4, 3, "RC1122", "INS-1", LocalDate.now().plusMonths(6), LocalDate.now().plusMonths(6)
        );
        ReflectionTestUtils.setField(vehicle, "id", 200L);

        ride = new Ride(
                driverProfile, vehicle, "DEL", "IGI", "T3", "Pillar 1",
                "Cyber City", "Gurugram", Instant.now().plus(3, ChronoUnit.HOURS),
                3, 2, new BigDecimal("500.00"), null
        );
        ReflectionTestUtils.setField(ride, "id", 500L);
        ride.reserveCapacity(2, 1);

        booking = new Booking(
                "BK-RM-1001", "idem-bk-1", ride, passengerProfile, RideOptionType.SHARED_POOL,
                2, 2, 1, new BigDecimal("500.00"), new BigDecimal("1000.00"), null,
                BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("1000.00"),
                new BigDecimal("100.00"), new BigDecimal("900.00"), Instant.now().plus(10, ChronoUnit.MINUTES)
        );
        ReflectionTestUtils.setField(booking, "id", 700L);
    }

    @Test
    void initiatesVerifiesAndIdempotentlyConfirmsBookingPayment() {
        when(userRepository.findByEmail("passenger@test.com")).thenReturn(Optional.of(passengerUser));
        when(passengerProfileRepository.findByUserId(1L)).thenReturn(Optional.of(booking.getPassengerProfile()));
        when(bookingRepository.findByIdWithDetails(700L)).thenReturn(Optional.of(booking));
        when(paymentRepository.findByIdempotencyKey("idem-pay-1")).thenReturn(Optional.empty());
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> {
            Payment p = inv.getArgument(0);
            ReflectionTestUtils.setField(p, "id", 800L);
            return p;
        });

        PaymentResponse initiated = paymentService.initiatePayment(
                "passenger@test.com",
                new InitiatePaymentRequest(700L, PaymentType.ADVANCE_DEPOSIT, "idem-pay-1")
        );
        assertEquals(PaymentStatus.INITIATED, initiated.status());
        assertEquals(new BigDecimal("100.00"), initiated.amount());

        Payment payment = new Payment(
                initiated.transactionReference(), "idem-pay-1", booking, PaymentType.ADVANCE_DEPOSIT,
                "SANDBOX", initiated.gatewayOrderId(), new BigDecimal("100.00"), "INR"
        );
        ReflectionTestUtils.setField(payment, "id", 800L);
        when(paymentRepository.findByTransactionReferenceWithBooking(initiated.transactionReference()))
                .thenReturn(Optional.of(payment));

        String validSig = SandboxPaymentGatewayClient.computeHmacSha256(
                initiated.gatewayOrderId() + "|pay_sbx_123", SANDBOX_SECRET
        );
        PaymentResponse verified = paymentService.verifyPayment(
                "passenger@test.com",
                new VerifyPaymentRequest(initiated.transactionReference(), initiated.gatewayOrderId(), "pay_sbx_123", validSig)
        );
        assertEquals(PaymentStatus.CAPTURED, verified.status());
        assertEquals(BookingStatus.CONFIRMED, booking.getStatus());
        assertEquals(new BigDecimal("100.00"), booking.getPaidAmount());

        // Duplicate webhook callback does NOT double-credit paidAmount
        String rawPayload = "{\"eventType\":\"PAYMENT_CAPTURED\"}";
        String webhookSig = SandboxPaymentGatewayClient.computeHmacSha256(rawPayload, SANDBOX_SECRET);
        PaymentResponse dupWebhook = paymentService.handleWebhook(
                webhookSig,
                rawPayload,
                new PaymentWebhookRequest("PAYMENT_CAPTURED", initiated.transactionReference(), initiated.gatewayOrderId(), "pay_sbx_123", null)
        );
        assertEquals(PaymentStatus.CAPTURED, dupWebhook.status());
        assertEquals(new BigDecimal("100.00"), booking.getPaidAmount());
    }

    @Test
    void invalidSignatureReleasesSeatsAndCancelsPendingBooking() {
        Payment payment = new Payment(
                "PAY-RM-BAD", "idem-bad", booking, PaymentType.ADVANCE_DEPOSIT,
                "SANDBOX", "ord_sbx_bad", new BigDecimal("100.00"), "INR"
        );
        ReflectionTestUtils.setField(payment, "id", 801L);

        when(userRepository.findByEmail("passenger@test.com")).thenReturn(Optional.of(passengerUser));
        when(passengerProfileRepository.findByUserId(1L)).thenReturn(Optional.of(booking.getPassengerProfile()));
        when(paymentRepository.findByTransactionReferenceWithBooking("PAY-RM-BAD")).thenReturn(Optional.of(payment));
        when(rideRepository.findByIdForUpdate(500L)).thenReturn(Optional.of(ride));

        assertThrows(
                InvalidRequestException.class,
                () -> paymentService.verifyPayment(
                        "passenger@test.com",
                        new VerifyPaymentRequest("PAY-RM-BAD", "ord_sbx_bad", "pay_sbx_123", "forged_sig")
                )
        );

        assertEquals(PaymentStatus.FAILED, payment.getStatus());
        assertEquals(BookingStatus.CANCELLED, booking.getStatus());
        assertEquals(3, ride.getAvailableSeats());
        assertEquals(2, ride.getAvailableLuggageBags());
    }

    @Test
    void cancelsBookingReleasesSeatsAndSupportsSafeRetryOnFailedRefund() {
        booking.confirm(Instant.now());
        booking.recordPaidAmount(new BigDecimal("100.00"));
        Payment capturedPayment = new Payment(
                "PAY-RM-OK", "idem-ok", booking, PaymentType.ADVANCE_DEPOSIT,
                "SANDBOX", "ord_sbx_ok", new BigDecimal("100.00"), "INR"
        );
        capturedPayment.markCaptured("pay_FAIL_REFUND_123", Instant.now());
        ReflectionTestUtils.setField(capturedPayment, "id", 802L);

        when(userRepository.findByEmail("passenger@test.com")).thenReturn(Optional.of(passengerUser));
        when(passengerProfileRepository.findByUserId(1L)).thenReturn(Optional.of(booking.getPassengerProfile()));
        when(bookingRepository.findByIdWithDetails(700L)).thenReturn(Optional.of(booking));
        when(refundRepository.existsByBookingId(700L)).thenReturn(false);
        when(rideRepository.findByIdForUpdate(500L)).thenReturn(Optional.of(ride));
        when(paymentRepository.findFirstByBookingIdAndStatusOrderByPaidAtDesc(700L, PaymentStatus.CAPTURED))
                .thenReturn(Optional.of(capturedPayment));
        when(refundRepository.save(any(Refund.class))).thenAnswer(inv -> {
            Refund rf = inv.getArgument(0);
            ReflectionTestUtils.setField(rf, "id", 900L);
            return rf;
        });

        BookingCancellationResponse cancellation = cancellationAndRefundService.cancelBookingByPassenger(
                "passenger@test.com",
                700L,
                new CancelBookingRequest("Flight rescheduled to tomorrow morning.")
        );

        assertEquals(BookingStatus.CANCELLED, cancellation.booking().status());
        assertEquals(RefundStatus.FAILED, cancellation.refund().status());
        assertEquals(1, cancellation.refund().retryCount());
        assertEquals(3, ride.getAvailableSeats());

        // Duplicate cancellation rejected
        assertThrows(
                InvalidRequestException.class,
                () -> cancellationAndRefundService.cancelBookingByPassenger(
                        "passenger@test.com", 700L, new CancelBookingRequest("Duplicate cancel attempt.")
                )
        );

        // Retry with fixed gatewayPaymentId succeeds and logs admin audit entry
        ReflectionTestUtils.setField(capturedPayment, "gatewayPaymentId", "pay_sbx_fixed");
        Refund failedRefund = new Refund(
                cancellation.refund().refundReference(), booking, capturedPayment,
                new BigDecimal("50.00"), new BigDecimal("5.00"), RefundStatus.FAILED, "Flight rescheduled"
        );
        ReflectionTestUtils.setField(failedRefund, "id", 900L);

        when(userRepository.findByEmail("admin@test.com")).thenReturn(Optional.of(adminUser));
        when(refundRepository.findByIdWithDetails(900L)).thenReturn(Optional.of(failedRefund));

        RefundResponse retried = cancellationAndRefundService.retryFailedRefund("admin@test.com", 900L);
        assertEquals(RefundStatus.PROCESSED, retried.status());
        verify(adminActivityLogRepository).save(any(AdminActivityLog.class));

        // Retrying an already PROCESSED refund is rejected
        assertThrows(InvalidRequestException.class, () -> cancellationAndRefundService.retryFailedRefund("admin@test.com", 900L));
    }

    @Test
    void initiatePaymentExpiryFallbackReleasesSeatsAndRejectsCancelledRide() {
        Booking expiredBooking = new Booking(
                "BK-RM-EXP", "idem-exp", ride, booking.getPassengerProfile(), RideOptionType.SHARED_POOL,
                2, 2, 1, new BigDecimal("500.00"), new BigDecimal("1000.00"), null,
                BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("1000.00"),
                new BigDecimal("100.00"), new BigDecimal("900.00"), Instant.now().minus(1, ChronoUnit.MINUTES)
        );
        ReflectionTestUtils.setField(expiredBooking, "id", 710L);

        when(userRepository.findByEmail("passenger@test.com")).thenReturn(Optional.of(passengerUser));
        when(passengerProfileRepository.findByUserId(1L)).thenReturn(Optional.of(booking.getPassengerProfile()));
        when(paymentRepository.findByIdempotencyKey("idem-pay-exp")).thenReturn(Optional.empty());
        when(bookingRepository.findByIdWithDetails(710L)).thenReturn(Optional.of(expiredBooking));
        when(rideRepository.findByIdForUpdate(500L)).thenReturn(Optional.of(ride));

        assertThrows(
                InvalidRequestException.class,
                () -> paymentService.initiatePayment(
                        "passenger@test.com",
                        new InitiatePaymentRequest(710L, PaymentType.ADVANCE_DEPOSIT, "idem-pay-exp")
                )
        );

        assertEquals(BookingStatus.EXPIRED, expiredBooking.getStatus());
        assertEquals(3, ride.getAvailableSeats());
        assertEquals(2, ride.getAvailableLuggageBags());

        // Cancelled ride also blocks payment initiation
        when(bookingRepository.findByIdWithDetails(700L)).thenReturn(Optional.of(booking));
        ride.cancelRide("Driver emergency cancellation.", Instant.now());
        assertThrows(
                InvalidRequestException.class,
                () -> paymentService.initiatePayment(
                        "passenger@test.com",
                        new InitiatePaymentRequest(700L, PaymentType.ADVANCE_DEPOSIT, "idem-pay-cancelled")
                )
        );
    }

    @Test
    void lateWebhookAfterExpiryReconcilesRefundWithoutConfirmingBookingAndBlocksDuplicateGatewayPaymentId() {
        Booking expiredBooking = new Booking(
                "BK-RM-LATE", "idem-late", ride, booking.getPassengerProfile(), RideOptionType.SHARED_POOL,
                2, 2, 1, new BigDecimal("500.00"), new BigDecimal("1000.00"), null,
                BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("1000.00"),
                new BigDecimal("100.00"), new BigDecimal("900.00"), Instant.now().minus(2, ChronoUnit.MINUTES)
        );
        ReflectionTestUtils.setField(expiredBooking, "id", 720L);

        Payment latePayment = new Payment(
                "PAY-RM-LATE", "idem-late-pay", expiredBooking, PaymentType.ADVANCE_DEPOSIT,
                "SANDBOX", "ord_sbx_late", new BigDecimal("100.00"), "INR"
        );
        ReflectionTestUtils.setField(latePayment, "id", 820L);

        Payment otherPayment = new Payment(
                "PAY-RM-OTHER", "idem-other", booking, PaymentType.ADVANCE_DEPOSIT,
                "SANDBOX", "ord_sbx_other", new BigDecimal("100.00"), "INR"
        );
        ReflectionTestUtils.setField(otherPayment, "id", 821L);

        when(paymentRepository.findByTransactionReferenceWithBooking("PAY-RM-LATE")).thenReturn(Optional.of(latePayment));
        when(paymentRepository.findByGatewayPaymentId("pay_dup_999")).thenReturn(Optional.of(otherPayment));

        String rawPayload = "{\"eventType\":\"PAYMENT_CAPTURED\"}";
        String sig = SandboxPaymentGatewayClient.computeHmacSha256(rawPayload, SANDBOX_SECRET);

        // Duplicate gatewayPaymentId belonging to another payment is rejected
        assertThrows(
                InvalidRequestException.class,
                () -> paymentService.handleWebhook(
                        sig, rawPayload,
                        new PaymentWebhookRequest("PAYMENT_CAPTURED", "PAY-RM-LATE", "ord_sbx_late", "pay_dup_999", null)
                )
        );

        // Late capture after expiry: booking stays EXPIRED, seats released, 100% reconciliation refund processed
        when(paymentRepository.findByGatewayPaymentId("pay_late_ok")).thenReturn(Optional.empty());
        when(rideRepository.findByIdForUpdate(500L)).thenReturn(Optional.of(ride));
        when(refundRepository.existsByBookingId(720L)).thenReturn(false);
        when(refundRepository.save(any(Refund.class))).thenAnswer(inv -> inv.getArgument(0));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));

        PaymentResponse reconciled = paymentService.handleWebhook(
                sig, rawPayload,
                new PaymentWebhookRequest("PAYMENT_CAPTURED", "PAY-RM-LATE", "ord_sbx_late", "pay_late_ok", null)
        );

        assertEquals(PaymentStatus.REFUNDED, reconciled.status());
        assertEquals(BookingStatus.EXPIRED, expiredBooking.getStatus());
        assertEquals(3, ride.getAvailableSeats());
        assertEquals(2, ride.getAvailableLuggageBags());
        verify(refundRepository).save(any(Refund.class));

        // Duplicate late webhook retry is idempotent and does not trigger another refund
        PaymentResponse retry = paymentService.handleWebhook(
                sig, rawPayload,
                new PaymentWebhookRequest("PAYMENT_CAPTURED", "PAY-RM-LATE", "ord_sbx_late", "pay_late_ok", null)
        );
        assertEquals(PaymentStatus.REFUNDED, retry.status());

        // Late PAYMENT_FAILED after CAPTURED/REFUNDED never releases seats or cancels a confirmed booking
        booking.confirm(Instant.now());
        Payment capturedBookingPayment = new Payment(
                "PAY-RM-CONF", "idem-conf", booking, PaymentType.ADVANCE_DEPOSIT,
                "SANDBOX", "ord_sbx_conf", new BigDecimal("100.00"), "INR"
        );
        capturedBookingPayment.markCaptured("pay_conf_1", Instant.now());
        when(paymentRepository.findByTransactionReferenceWithBooking("PAY-RM-CONF")).thenReturn(Optional.of(capturedBookingPayment));

        PaymentResponse failedIgnored = paymentService.handleWebhook(
                sig, rawPayload,
                new PaymentWebhookRequest("PAYMENT_FAILED", "PAY-RM-CONF", "ord_sbx_conf", null, "Late failure")
        );
        assertEquals(PaymentStatus.CAPTURED, failedIgnored.status());
        assertEquals(BookingStatus.CONFIRMED, booking.getStatus());
    }

    @Test
    void driverRideCancellationCascadesToPendingAndConfirmedBookingsWithFullRefund() {
        Booking pendingBooking = new Booking(
                "BK-RM-PEND", "idem-pend", ride, booking.getPassengerProfile(), RideOptionType.SHARED_POOL,
                1, 1, 1, new BigDecimal("500.00"), new BigDecimal("500.00"), null,
                BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("500.00"),
                new BigDecimal("50.00"), new BigDecimal("450.00"), Instant.now().plus(10, ChronoUnit.MINUTES)
        );
        ReflectionTestUtils.setField(pendingBooking, "id", 730L);

        // Confirmed booking even within 30 minutes of departure gets 100% refund on driver cancellation
        ReflectionTestUtils.setField(ride, "departureTime", Instant.now().plus(30, ChronoUnit.MINUTES));
        booking.confirm(Instant.now());
        booking.recordPaidAmount(new BigDecimal("100.00"));
        Payment capturedPayment = new Payment(
                "PAY-RM-DRV", "idem-drv", booking, PaymentType.ADVANCE_DEPOSIT,
                "SANDBOX", "ord_sbx_drv", new BigDecimal("100.00"), "INR"
        );
        capturedPayment.markCaptured("pay_sbx_drv", Instant.now());

        // Simulate 3 seats reserved across both bookings (2 + 1)
        ride.releaseCapacity(2, 1);
        ride.reserveCapacity(3, 2);

        when(bookingRepository.findAllByRideIdAndStatusInWithDetails(
                500L, java.util.List.of(BookingStatus.PENDING_PAYMENT, BookingStatus.CONFIRMED)
        )).thenReturn(java.util.List.of(pendingBooking, booking));
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> inv.getArgument(0));
        when(refundRepository.existsByBookingId(700L)).thenReturn(false);
        when(paymentRepository.findFirstByBookingIdAndStatusOrderByPaidAtDesc(700L, PaymentStatus.CAPTURED))
                .thenReturn(Optional.of(capturedPayment));
        when(refundRepository.save(any(Refund.class))).thenAnswer(inv -> inv.getArgument(0));

        cancellationAndRefundService.cancelActiveBookingsForDriverRide(
                ride, 2L, "Vehicle breakdown before airport pickup.", Instant.now()
        );

        assertEquals(BookingStatus.CANCELLED, pendingBooking.getStatus());
        assertEquals(BookingStatus.CANCELLED, booking.getStatus());
        assertEquals(3, ride.getAvailableSeats());
        assertEquals(2, ride.getAvailableLuggageBags());
        assertEquals(PaymentStatus.REFUNDED, capturedPayment.getStatus());
        verify(refundRepository).save(any(Refund.class));
    }
}
