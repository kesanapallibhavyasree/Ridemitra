package com.ridemitra.backend.security;

import com.ridemitra.backend.entity.Booking;
import com.ridemitra.backend.entity.DriverProfile;
import com.ridemitra.backend.entity.PassengerProfile;
import com.ridemitra.backend.entity.Payment;
import com.ridemitra.backend.entity.Ride;
import com.ridemitra.backend.entity.User;
import com.ridemitra.backend.entity.Vehicle;
import com.ridemitra.backend.entity.enums.BookingStatus;
import com.ridemitra.backend.entity.enums.PaymentType;
import com.ridemitra.backend.entity.enums.RideOptionType;
import com.ridemitra.backend.entity.enums.UserRole;
import com.ridemitra.backend.entity.enums.UserStatus;
import com.ridemitra.backend.entity.enums.VehicleCategory;
import com.ridemitra.backend.repository.AdminActivityLogRepository;
import com.ridemitra.backend.repository.BookingRepository;
import com.ridemitra.backend.repository.DriverProfileRepository;
import com.ridemitra.backend.repository.PassengerProfileRepository;
import com.ridemitra.backend.repository.PaymentRepository;
import com.ridemitra.backend.repository.RefreshTokenRepository;
import com.ridemitra.backend.repository.RefundRepository;
import com.ridemitra.backend.repository.RideRepository;
import com.ridemitra.backend.repository.UserRepository;
import com.ridemitra.backend.repository.VehicleRepository;
import com.ridemitra.backend.service.JwtService;
import com.ridemitra.backend.service.SandboxPaymentGatewayClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class BookingPaymentControllerSecurityIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtService jwtService;

    @MockitoBean
    private UserRepository userRepository;

    @MockitoBean
    private PassengerProfileRepository passengerProfileRepository;

    @MockitoBean
    private DriverProfileRepository driverProfileRepository;

    @MockitoBean
    private RefreshTokenRepository refreshTokenRepository;

    @MockitoBean
    private VehicleRepository vehicleRepository;

    @MockitoBean
    private AdminActivityLogRepository adminActivityLogRepository;

    @MockitoBean
    private RideRepository rideRepository;

    @MockitoBean
    private BookingRepository bookingRepository;

    @MockitoBean
    private PaymentRepository paymentRepository;

    @MockitoBean
    private RefundRepository refundRepository;

    private User passengerUser;
    private User driverUser;
    private User adminUser;
    private PassengerProfile passengerProfile;
    private DriverProfile driverProfile;
    private Ride ride;
    private Booking booking;

    private String passengerJwt;
    private String driverJwt;
    private String adminJwt;

    @BeforeEach
    void setUp() {
        passengerUser = new User("Sneha", "passenger@test.com", "+919870000001", "h", UserRole.PASSENGER, UserStatus.ACTIVE);
        ReflectionTestUtils.setField(passengerUser, "id", 1L);
        passengerProfile = new PassengerProfile(passengerUser);
        ReflectionTestUtils.setField(passengerProfile, "id", 10L);

        driverUser = new User("Suresh", "driver@test.com", "+919870000002", "h", UserRole.DRIVER, UserStatus.ACTIVE);
        ReflectionTestUtils.setField(driverUser, "id", 2L);
        driverProfile = new DriverProfile(driverUser, "DL0120200001234", LocalDate.now().plusYears(3));
        driverProfile.approve("Verified", Instant.now());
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

        booking = new Booking(
                "BK-RM-500", "idem-bk-500", ride, passengerProfile, RideOptionType.SHARED_POOL,
                1, 1, 1, new BigDecimal("500.00"), new BigDecimal("500.00"), null,
                BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("500.00"),
                new BigDecimal("50.00"), new BigDecimal("450.00"), Instant.now().plus(10, ChronoUnit.MINUTES)
        );
        ReflectionTestUtils.setField(booking, "id", 700L);

        adminUser = new User("Admin", "admin@test.com", "+919870000099", "h", UserRole.ADMIN, UserStatus.ACTIVE);
        ReflectionTestUtils.setField(adminUser, "id", 99L);

        when(userRepository.findByEmail("passenger@test.com")).thenReturn(Optional.of(passengerUser));
        when(userRepository.findByEmail("driver@test.com")).thenReturn(Optional.of(driverUser));
        when(userRepository.findByEmail("admin@test.com")).thenReturn(Optional.of(adminUser));
        when(passengerProfileRepository.findByUserId(1L)).thenReturn(Optional.of(passengerProfile));
        when(driverProfileRepository.findByUserId(2L)).thenReturn(Optional.of(driverProfile));

        passengerJwt = jwtService.generateAccessToken(passengerUser);
        driverJwt = jwtService.generateAccessToken(driverUser);
        adminJwt = jwtService.generateAccessToken(adminUser);
    }

    @Test
    void enforcesAuthenticationAndRoleBoundariesAcrossBookingPaymentAndAdminEndpoints() throws Exception {
        mockMvc.perform(get("/api/passenger/bookings")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/driver/rides/500/bookings")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/bookings")).andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/passenger/bookings")
                        .header("Authorization", "Bearer " + driverJwt))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/driver/rides/500/bookings")
                        .header("Authorization", "Bearer " + passengerJwt))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/admin/refunds")
                        .header("Authorization", "Bearer " + passengerJwt))
                .andExpect(status().isForbidden());
    }

    @Test
    void mapsOptimisticLockingConflictToHttp409() throws Exception {
        when(rideRepository.findByIdForUpdate(500L)).thenReturn(Optional.of(ride));
        when(rideRepository.save(any(Ride.class)))
                .thenThrow(new ObjectOptimisticLockingFailureException(Ride.class, 500L));

        mockMvc.perform(post("/api/passenger/bookings")
                        .header("Authorization", "Bearer " + passengerJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "rideId": 500,
                                    "requestedSeats": 1,
                                    "luggageBagsBooked": 1,
                                    "rideOptionType": "SHARED_POOL",
                                    "idempotencyKey": "idem-lock-conflict-01"
                                }
                                """))
                .andExpect(status().isConflict());
    }

    @Test
    void handlesBookingCreationPaymentWebhookAndDriverAdminEndpoints() throws Exception {
        when(rideRepository.findByIdForUpdate(500L)).thenReturn(Optional.of(ride));
        when(rideRepository.findByIdWithDetails(500L)).thenReturn(Optional.of(ride));
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> {
            Booking b = inv.getArgument(0);
            ReflectionTestUtils.setField(b, "id", 701L);
            return b;
        });

        mockMvc.perform(post("/api/passenger/bookings")
                        .header("Authorization", "Bearer " + passengerJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "rideId": 500,
                                    "requestedSeats": 1,
                                    "luggageBagsBooked": 1,
                                    "rideOptionType": "SOLO_RIDE",
                                    "idempotencyKey": "idem-solo-booking-01"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.bookingId").value(701))
                .andExpect(jsonPath("$.discountCode").value("SOLO10"))
                .andExpect(jsonPath("$.finalAmount").value(1350.0))
                .andExpect(jsonPath("$.advanceAmount").value(135.0))
                .andExpect(jsonPath("$.status").value("PENDING_PAYMENT"));

        // Webhook with invalid signature returns 403
        String webhookBody = "{\"eventType\":\"PAYMENT_CAPTURED\",\"transactionReference\":\"PAY-RM-1\",\"gatewayOrderId\":\"ord_1\",\"gatewayPaymentId\":\"pay_1\"}";
        mockMvc.perform(post("/api/payments/webhook")
                        .header("X-Payment-Signature", "invalid_sig")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(webhookBody))
                .andExpect(status().isForbidden());

        // Valid webhook signature succeeds idempotently
        Payment payment = new Payment("PAY-RM-1", "idem-p1", booking, PaymentType.ADVANCE_DEPOSIT, "SANDBOX", "ord_1", new BigDecimal("50.00"), "INR");
        when(paymentRepository.findByTransactionReferenceWithBooking("PAY-RM-1")).thenReturn(Optional.of(payment));
        String validWebhookSig = SandboxPaymentGatewayClient.computeHmacSha256(webhookBody, "ridemitra-sandbox-hmac-dev-key");

        mockMvc.perform(post("/api/payments/webhook")
                        .header("X-Payment-Signature", validWebhookSig)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(webhookBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CAPTURED"));

        // Driver ride bookings & Admin bookings endpoints
        when(bookingRepository.findDriverRideBookingsFiltered(any(), any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(booking)));
        mockMvc.perform(get("/api/driver/rides/500/bookings")
                        .header("Authorization", "Bearer " + driverJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].bookingReference").value("BK-RM-500"));

        when(bookingRepository.findAllAdminFiltered(any(), any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(booking)));
        mockMvc.perform(get("/api/admin/bookings")
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].bookingReference").value("BK-RM-500"));
    }
}
