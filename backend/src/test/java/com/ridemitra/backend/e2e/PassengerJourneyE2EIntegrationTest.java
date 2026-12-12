package com.ridemitra.backend.e2e;

import com.ridemitra.backend.dto.RideMatchRequest;
import com.ridemitra.backend.entity.Booking;
import com.ridemitra.backend.entity.DriverProfile;
import com.ridemitra.backend.entity.Ride;
import com.ridemitra.backend.entity.User;
import com.ridemitra.backend.entity.Vehicle;
import com.ridemitra.backend.entity.enums.RideOptionType;
import com.ridemitra.backend.entity.enums.RideStatus;
import com.ridemitra.backend.entity.enums.UserRole;
import com.ridemitra.backend.entity.enums.UserStatus;
import com.ridemitra.backend.entity.enums.VehicleCategory;
import com.ridemitra.backend.repository.BookingRepository;
import com.ridemitra.backend.repository.DriverProfileRepository;
import com.ridemitra.backend.repository.PassengerProfileRepository;
import com.ridemitra.backend.repository.PaymentRepository;
import com.ridemitra.backend.repository.RefreshTokenRepository;
import com.ridemitra.backend.repository.RefundRepository;
import com.ridemitra.backend.repository.RideRepository;
import com.ridemitra.backend.repository.RideRequestRejectionRepository;
import com.ridemitra.backend.repository.RideRequestRepository;
import com.ridemitra.backend.repository.UserRepository;
import com.ridemitra.backend.repository.VehicleRepository;
import com.ridemitra.backend.service.BookingService;
import com.ridemitra.backend.service.JwtService;
import com.ridemitra.backend.service.RideMatchingService;
import com.ridemitra.backend.service.SandboxPaymentGatewayClient;
import org.springframework.test.util.ReflectionTestUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Full end-to-end passenger journey integration tests against real Spring Security,
 * controllers, services, repositories, and H2 MySQL-mode database.
 */
@SpringBootTest
@ActiveProfiles("jpa-test")
class PassengerJourneyE2EIntegrationTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private ObjectMapper objectMapper;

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
    private JwtService jwtService;

    @Autowired
    private BookingService bookingService;

    @Autowired
    private RideMatchingService rideMatchingService;

    @Value("${app.payment.sandbox.hmac-secret:ridemitra-sandbox-hmac-dev-key}")
    private String sandboxSecret;

    private MockMvc mockMvc;
    private Ride eligibleRide;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();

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
                "Suresh Driver", "suresh.e2e@test.com", "+919800001001", "hash", UserRole.DRIVER, UserStatus.ACTIVE
        ));
        DriverProfile driverProfile = new DriverProfile(driverUser, "DL0120200011111", LocalDate.now().plusYears(3));
        driverProfile.approve("Verified", Instant.now());
        driverProfile = driverProfileRepository.save(driverProfile);

        Vehicle vehicle = vehicleRepository.save(new Vehicle(
                driverProfile, "DL01E2E100", "Maruti", "Dzire", 2023, VehicleCategory.SEDAN,
                4, 3, "RC-E2E-1", "INS-E2E-1", LocalDate.now().plusMonths(6), LocalDate.now().plusMonths(6)
        ));

        eligibleRide = rideRepository.save(new Ride(
                driverProfile, vehicle, "DEL", "IGI Airport", "Terminal 3", "Pillar 14B",
                "DLF Cyber City", "Gurugram", Instant.now().plus(3, ChronoUnit.HOURS),
                3, 3, new BigDecimal("500.00"), "E2E test ride"
        ));
    }

    @Test
    void completeSharedPoolJourneySearchMatchBookPayVerifyMyRidesAndCancel() throws Exception {
        String accessToken = registerPassengerAndGetToken("p.shared@test.com", "+919800001002");

        // 1. Match rides (SHARED_POOL)
        String preferredTime = Instant.now().plus(3, ChronoUnit.HOURS).toString();
        String matchPayload = """
                {
                  "sourceAirportCode": "DEL",
                  "preferredTerminal": "Terminal 3",
                  "destinationName": "DLF Cyber City",
                  "destinationLocality": "Gurugram",
                  "preferredDepartureTime": "%s",
                  "maxEarlyMinutes": 45,
                  "maxWaitingMinutes": 60,
                  "requestedSeats": 1,
                  "requiredLuggageBags": 1,
                  "rideOptionType": "SHARED_POOL",
                  "includeAlternatives": true
                }
                """.formatted(preferredTime);

        mockMvc.perform(post("/api/passenger/matches")
                        .header("Authorization", "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(matchPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.matches[0].ride.rideId").value(eligibleRide.getId()));

        // 2. View Ride Details
        mockMvc.perform(get("/api/passenger/rides/" + eligibleRide.getId())
                        .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.availableSeats").value(3))
                .andExpect(jsonPath("$.farePerPassenger").value(500.00));

        // 3. Create PENDING_PAYMENT booking (and verify idempotent duplicate click)
        String bookingPayload = """
                {
                  "rideId": %d,
                  "requestedSeats": 1,
                  "luggageBagsBooked": 1,
                  "rideOptionType": "SHARED_POOL",
                  "idempotencyKey": "e2e-shared-bk-01"
                }
                """.formatted(eligibleRide.getId());

        MvcResult bkRes = mockMvc.perform(post("/api/passenger/bookings")
                        .header("Authorization", "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bookingPayload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING_PAYMENT"))
                .andExpect(jsonPath("$.finalAmount").value(500.00))
                .andExpect(jsonPath("$.advanceAmount").value(50.00))
                .andExpect(jsonPath("$.remainingAmount").value(450.00))
                .andReturn();

        JsonNode bkJson = objectMapper.readTree(bkRes.getResponse().getContentAsString());
        long bookingId = bkJson.get("bookingId").asLong();

        // Duplicate click with same idempotencyKey returns same booking without reserving extra seats
        mockMvc.perform(post("/api/passenger/bookings")
                        .header("Authorization", "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bookingPayload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.bookingId").value(bookingId));

        Ride afterReserve = rideRepository.findById(eligibleRide.getId()).orElseThrow();
        assertEquals(2, afterReserve.getAvailableSeats());
        assertEquals(2, afterReserve.getAvailableLuggageBags());

        // 4. Initiate 10% Advance Payment
        String initPayload = """
                {
                  "bookingId": %d,
                  "paymentType": "ADVANCE_DEPOSIT",
                  "idempotencyKey": "e2e-shared-pay-01"
                }
                """.formatted(bookingId);

        MvcResult payInitRes = mockMvc.perform(post("/api/passenger/payments/initiate")
                        .header("Authorization", "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(initPayload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("INITIATED"))
                .andExpect(jsonPath("$.amount").value(50.00))
                .andReturn();

        JsonNode payJson = objectMapper.readTree(payInitRes.getResponse().getContentAsString());
        String txRef = payJson.get("transactionReference").asText();
        String orderId = payJson.get("gatewayOrderId").asText();
        String gatewayPayId = "pay_sbx_e2e_shared";
        String sig = SandboxPaymentGatewayClient.computeHmacSha256(orderId + "|" + gatewayPayId, sandboxSecret);

        // 5. Verify Sandbox Payment -> CONFIRMED
        String verifyPayload = """
                {
                  "transactionReference": "%s",
                  "gatewayOrderId": "%s",
                  "gatewayPaymentId": "%s",
                  "gatewaySignature": "%s"
                }
                """.formatted(txRef, orderId, gatewayPayId, sig);

        mockMvc.perform(post("/api/passenger/payments/verify")
                        .header("Authorization", "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(verifyPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CAPTURED"));

        // 6. Verify visible in My Rides
        mockMvc.perform(get("/api/passenger/bookings")
                        .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].bookingId").value(bookingId))
                .andExpect(jsonPath("$.content[0].status").value("CONFIRMED"))
                .andExpect(jsonPath("$.content[0].paidAmount").value(50.00));

        // 7. Cancel > 60m before departure -> 5% refund (25.00) and seats released
        mockMvc.perform(post("/api/passenger/bookings/" + bookingId + "/cancel")
                        .header("Authorization", "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Passenger flight rescheduled by airline.\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.booking.status").value("CANCELLED"))
                .andExpect(jsonPath("$.refund.refundAmount").value(25.00))
                .andExpect(jsonPath("$.refund.status").value("PROCESSED"));

        Ride afterCancel = rideRepository.findById(eligibleRide.getId()).orElseThrow();
        assertEquals(3, afterCancel.getAvailableSeats());
        assertEquals(3, afterCancel.getAvailableLuggageBags());
    }

    @Test
    void completeSoloRideJourneyAppliesSolo10AndConfirmsInMyRides() throws Exception {
        String accessToken = registerPassengerAndGetToken("p.solo@test.com", "+919800001003");
        String preferredTime = Instant.now().plus(3, ChronoUnit.HOURS).toString();

        String matchPayload = """
                {
                  "sourceAirportCode": "DEL",
                  "preferredTerminal": "Terminal 3",
                  "destinationName": "DLF Cyber City",
                  "destinationLocality": "Gurugram",
                  "preferredDepartureTime": "%s",
                  "maxEarlyMinutes": 45,
                  "maxWaitingMinutes": 60,
                  "requestedSeats": 1,
                  "requiredLuggageBags": 1,
                  "rideOptionType": "SOLO_RIDE",
                  "includeAlternatives": true
                }
                """.formatted(preferredTime);

        mockMvc.perform(post("/api/passenger/matches")
                        .header("Authorization", "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(matchPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.matches[0].ride.rideId").value(eligibleRide.getId()));

        String bookingPayload = """
                {
                  "rideId": %d,
                  "requestedSeats": 1,
                  "luggageBagsBooked": 2,
                  "rideOptionType": "SOLO_RIDE",
                  "idempotencyKey": "e2e-solo-bk-01"
                }
                """.formatted(eligibleRide.getId());

        MvcResult bkRes = mockMvc.perform(post("/api/passenger/bookings")
                        .header("Authorization", "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bookingPayload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING_PAYMENT"))
                .andExpect(jsonPath("$.discountCode").value("SOLO10"))
                .andExpect(jsonPath("$.originalAmount").value(1500.00))
                .andExpect(jsonPath("$.discountAmount").value(150.00))
                .andExpect(jsonPath("$.finalAmount").value(1350.00))
                .andExpect(jsonPath("$.advanceAmount").value(135.00))
                .andExpect(jsonPath("$.remainingAmount").value(1215.00))
                .andReturn();

        long bookingId = objectMapper.readTree(bkRes.getResponse().getContentAsString()).get("bookingId").asLong();
        Ride fullRide = rideRepository.findById(eligibleRide.getId()).orElseThrow();
        assertEquals(RideStatus.FULL, fullRide.getStatus());
        assertEquals(0, fullRide.getAvailableSeats());

        MvcResult payInitRes = mockMvc.perform(post("/api/passenger/payments/initiate")
                        .header("Authorization", "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookingId\":" + bookingId + ",\"paymentType\":\"ADVANCE_DEPOSIT\",\"idempotencyKey\":\"e2e-solo-pay-01\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.amount").value(135.00))
                .andReturn();

        JsonNode payJson = objectMapper.readTree(payInitRes.getResponse().getContentAsString());
        String txRef = payJson.get("transactionReference").asText();
        String orderId = payJson.get("gatewayOrderId").asText();
        String gatewayPayId = "pay_sbx_e2e_solo";
        String sig = SandboxPaymentGatewayClient.computeHmacSha256(orderId + "|" + gatewayPayId, sandboxSecret);

        mockMvc.perform(post("/api/passenger/payments/verify")
                        .header("Authorization", "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "transactionReference": "%s",
                                  "gatewayOrderId": "%s",
                                  "gatewayPaymentId": "%s",
                                  "gatewaySignature": "%s"
                                }
                                """.formatted(txRef, orderId, gatewayPayId, sig)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CAPTURED"));

        mockMvc.perform(get("/api/passenger/bookings")
                        .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].status").value("CONFIRMED"))
                .andExpect(jsonPath("$.content[0].paidAmount").value(135.00));

        assertTrue(bookingRepository.count() == 1);
    }

    @Test
    void driverPublishesRidePassengerBooksAndDriverSeesBookingsWithPrivacyAndIsolation() throws Exception {
        User driver1 = userRepository.save(new User(
                "Driver One", "driver1.e2e@test.com", "+919800002001", "hash", UserRole.DRIVER, UserStatus.ACTIVE
        ));
        DriverProfile dp1 = new DriverProfile(driver1, "DL0120200022221", LocalDate.now().plusYears(3));
        dp1.approve("Verified", Instant.now());
        dp1 = driverProfileRepository.save(dp1);
        vehicleRepository.save(new Vehicle(
                dp1, "DL01DRV101", "Maruti", "Dzire", 2023, VehicleCategory.SEDAN,
                4, 3, "RC-D1", "INS-D1", LocalDate.now().plusMonths(6), LocalDate.now().plusMonths(6)
        ));

        User driver2 = userRepository.save(new User(
                "Driver Two", "driver2.e2e@test.com", "+919800002002", "hash", UserRole.DRIVER, UserStatus.ACTIVE
        ));
        DriverProfile dp2 = new DriverProfile(driver2, "DL0120200022222", LocalDate.now().plusYears(3));
        dp2.approve("Verified", Instant.now());
        dp2 = driverProfileRepository.save(dp2);
        vehicleRepository.save(new Vehicle(
                dp2, "DL01DRV202", "Hyundai", "Aura", 2023, VehicleCategory.SEDAN,
                4, 3, "RC-D2", "INS-D2", LocalDate.now().plusMonths(6), LocalDate.now().plusMonths(6)
        ));

        String driver1Token = jwtService.generateAccessToken(driver1);
        String driver2Token = jwtService.generateAccessToken(driver2);
        String passengerToken = registerPassengerAndGetToken("p.cross@test.com", "+919800002003");
        String passenger2Token = registerPassengerAndGetToken("p.exp@test.com", "+919800002004");

        String departure = Instant.now().plus(4, ChronoUnit.HOURS).toString();
        MvcResult rideRes = mockMvc.perform(post("/api/driver/rides")
                        .header("Authorization", "Bearer " + driver1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "sourceAirportCode": "BOM",
                                  "sourceAirportName": "CSMIA Mumbai",
                                  "pickupTerminal": "Terminal 2",
                                  "pickupPillar": "Pillar 8",
                                  "destinationName": "Bandra Kurla Complex",
                                  "destinationLocality": "Bandra",
                                  "departureTime": "%s",
                                  "totalOfferedSeats": 3,
                                  "availableLuggageBags": 3,
                                  "farePerPassenger": 600.00
                                }
                                """.formatted(departure)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("SCHEDULED"))
                .andExpect(jsonPath("$.driverProfileId").value(dp1.getId()))
                .andReturn();

        long publishedRideId = objectMapper.readTree(rideRes.getResponse().getContentAsString()).get("rideId").asLong();

        mockMvc.perform(get("/api/passenger/rides/search")
                        .header("Authorization", "Bearer " + passengerToken)
                        .param("airportCode", "BOM")
                        .param("minSeats", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].rideId").value(publishedRideId));

        MvcResult bkRes = mockMvc.perform(post("/api/passenger/bookings")
                        .header("Authorization", "Bearer " + passengerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "rideId": %d,
                                  "requestedSeats": 1,
                                  "luggageBagsBooked": 1,
                                  "rideOptionType": "SHARED_POOL",
                                  "idempotencyKey": "e2e-cross-bk-1"
                                }
                                """.formatted(publishedRideId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING_PAYMENT"))
                .andReturn();

        long bookingId = objectMapper.readTree(bkRes.getResponse().getContentAsString()).get("bookingId").asLong();

        mockMvc.perform(get("/api/driver/bookings")
                        .header("Authorization", "Bearer " + driver1Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].bookingId").value(bookingId))
                .andExpect(jsonPath("$.content[0].status").value("PENDING_PAYMENT"))
                .andExpect(jsonPath("$.content[0].sourceAirportCode").value("BOM"))
                .andExpect(jsonPath("$.content[0].destinationName").value("Bandra Kurla Complex"))
                .andExpect(jsonPath("$.content[0].passengerPhone").doesNotExist());

        mockMvc.perform(get("/api/driver/bookings")
                        .header("Authorization", "Bearer " + driver2Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isEmpty());
        mockMvc.perform(get("/api/driver/rides/" + publishedRideId + "/bookings")
                        .header("Authorization", "Bearer " + driver2Token))
                .andExpect(status().isForbidden());

        MvcResult payInitRes = mockMvc.perform(post("/api/passenger/payments/initiate")
                        .header("Authorization", "Bearer " + passengerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookingId\":" + bookingId + ",\"paymentType\":\"ADVANCE_DEPOSIT\",\"idempotencyKey\":\"e2e-cross-pay-1\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("INITIATED"))
                .andReturn();

        // Initiating payment order alone must NEVER confirm the booking
        mockMvc.perform(get("/api/passenger/bookings/" + bookingId)
                        .header("Authorization", "Bearer " + passengerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING_PAYMENT"))
                .andExpect(jsonPath("$.paidAmount").value(0.00));

        mockMvc.perform(get("/api/driver/bookings")
                        .header("Authorization", "Bearer " + driver1Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].bookingId").value(bookingId))
                .andExpect(jsonPath("$.content[0].status").value("PENDING_PAYMENT"))
                .andExpect(jsonPath("$.content[0].passengerPhone").doesNotExist());
        JsonNode payJson = objectMapper.readTree(payInitRes.getResponse().getContentAsString());
        String sig = SandboxPaymentGatewayClient.computeHmacSha256(
                payJson.get("gatewayOrderId").asText() + "|pay_cross_1", sandboxSecret
        );
        mockMvc.perform(post("/api/passenger/payments/verify")
                        .header("Authorization", "Bearer " + passengerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "transactionReference": "%s",
                                  "gatewayOrderId": "%s",
                                  "gatewayPaymentId": "pay_cross_1",
                                  "gatewaySignature": "%s"
                                }
                                """.formatted(payJson.get("transactionReference").asText(), payJson.get("gatewayOrderId").asText(), sig)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CAPTURED"));

        mockMvc.perform(get("/api/driver/bookings")
                        .header("Authorization", "Bearer " + driver1Token)
                        .param("status", "CONFIRMED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].bookingId").value(bookingId))
                .andExpect(jsonPath("$.content[0].status").value("CONFIRMED"))
                .andExpect(jsonPath("$.content[0].paidAmount").value(60.00))
                .andExpect(jsonPath("$.content[0].remainingAmount").value(540.00))
                .andExpect(jsonPath("$.content[0].passengerPhone").value("+919800002003"));

        MvcResult expBkRes = mockMvc.perform(post("/api/passenger/bookings")
                        .header("Authorization", "Bearer " + passenger2Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "rideId": %d,
                                  "requestedSeats": 1,
                                  "luggageBagsBooked": 1,
                                  "rideOptionType": "SHARED_POOL",
                                  "idempotencyKey": "e2e-cross-bk-exp"
                                }
                                """.formatted(publishedRideId)))
                .andExpect(status().isCreated())
                .andReturn();
        long expBkId = objectMapper.readTree(expBkRes.getResponse().getContentAsString()).get("bookingId").asLong();
        Booking expBooking = bookingRepository.findById(expBkId).orElseThrow();
        ReflectionTestUtils.setField(expBooking, "paymentExpiresAt", Instant.now().minus(1, ChronoUnit.MINUTES));
        bookingRepository.saveAndFlush(expBooking);
        assertEquals(1, bookingService.expireOverduePendingBookings());

        mockMvc.perform(get("/api/driver/bookings")
                        .header("Authorization", "Bearer " + driver1Token)
                        .param("status", "EXPIRED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].bookingId").value(expBkId))
                .andExpect(jsonPath("$.content[0].status").value("EXPIRED"));
    }

    @Test
    void failedPaymentVerificationDoesNotConfirmBookingReleasesSeatsAndDriverSeesCancelled() throws Exception {
        User driver = userRepository.save(new User(
                "Fail Test Driver", "driver.fail@test.com", "+919800003001", "hash", UserRole.DRIVER, UserStatus.ACTIVE
        ));
        String driverToken = jwtService.generateAccessToken(driver);
        String passengerToken = registerPassengerAndGetToken("p.fail@test.com", "+919800003002");

        // Create a dedicated HYD ride owned by the failure-test driver
        DriverProfile dp = new DriverProfile(driver, "DL0120200033331", LocalDate.now().plusYears(3));
        dp.approve("Verified", Instant.now());
        dp = driverProfileRepository.save(dp);
        Vehicle veh = vehicleRepository.save(new Vehicle(
                dp, "DL01FAIL99", "Honda", "Amaze", 2023, VehicleCategory.SEDAN,
                4, 3, "RC-F1", "INS-F1", LocalDate.now().plusMonths(6), LocalDate.now().plusMonths(6)
        ));
        Ride ride = rideRepository.save(new Ride(
                dp, veh, "HYD", "RGIA Hyderabad", "Main Passenger Terminal", "Aeroplaza",
                "Gachibowli", "West Hyderabad", Instant.now().plus(4, ChronoUnit.HOURS),
                3, 3, new BigDecimal("500.00"), "Failure E2E ride"
        ));

        MvcResult bkRes = mockMvc.perform(post("/api/passenger/bookings")
                        .header("Authorization", "Bearer " + passengerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "rideId": %d,
                                  "requestedSeats": 1,
                                  "luggageBagsBooked": 1,
                                  "rideOptionType": "SHARED_POOL",
                                  "idempotencyKey": "e2e-fail-bk-1"
                                }
                                """.formatted(ride.getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING_PAYMENT"))
                .andReturn();
        long bookingId = objectMapper.readTree(bkRes.getResponse().getContentAsString()).get("bookingId").asLong();

        MvcResult payInitRes = mockMvc.perform(post("/api/passenger/payments/initiate")
                        .header("Authorization", "Bearer " + passengerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookingId\":" + bookingId + ",\"paymentType\":\"ADVANCE_DEPOSIT\",\"idempotencyKey\":\"e2e-fail-pay-1\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("INITIATED"))
                .andReturn();
        JsonNode payJson = objectMapper.readTree(payInitRes.getResponse().getContentAsString());

        // Booking must remain PENDING_PAYMENT until verified
        mockMvc.perform(get("/api/passenger/bookings/" + bookingId)
                        .header("Authorization", "Bearer " + passengerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING_PAYMENT"));

        // Invalid signature verification fails, does NOT confirm, and releases seats
        mockMvc.perform(post("/api/passenger/payments/verify")
                        .header("Authorization", "Bearer " + passengerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "transactionReference": "%s",
                                  "gatewayOrderId": "%s",
                                  "gatewayPaymentId": "pay_bad_1",
                                  "gatewaySignature": "bad_signature"
                                }
                                """.formatted(payJson.get("transactionReference").asText(), payJson.get("gatewayOrderId").asText())))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/passenger/bookings/" + bookingId)
                        .header("Authorization", "Bearer " + passengerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.paidAmount").value(0.00));

        mockMvc.perform(get("/api/passenger/bookings/" + bookingId + "/payment")
                        .header("Authorization", "Bearer " + passengerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("FAILED"));

        mockMvc.perform(get("/api/driver/bookings")
                        .header("Authorization", "Bearer " + driverToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].bookingId").value(bookingId))
                .andExpect(jsonPath("$.content[0].status").value("CANCELLED"))
                .andExpect(jsonPath("$.content[0].passengerPhone").doesNotExist());

        Ride afterFail = rideRepository.findById(ride.getId()).orElseThrow();
        assertEquals(3, afterFail.getAvailableSeats());
        assertEquals(3, afterFail.getAvailableLuggageBags());
    }

    @Test
    void duplicateAdvanceCaptureBlockedRemainingBalanceEqualsTotalMinusPaidAndRefundConsistent() throws Exception {
        User driver = userRepository.save(new User(
                "Balance Test Driver", "driver.bal@test.com", "+919800004001", "hash", UserRole.DRIVER, UserStatus.ACTIVE
        ));
        String driverToken = jwtService.generateAccessToken(driver);
        String passengerToken = registerPassengerAndGetToken("p.bal@test.com", "+919800004002");

        DriverProfile dp = new DriverProfile(driver, "DL0120200044441", LocalDate.now().plusYears(3));
        dp.approve("Verified", Instant.now());
        dp = driverProfileRepository.save(dp);
        Vehicle veh = vehicleRepository.save(new Vehicle(
                dp, "DL01BAL500", "Maruti", "Ciaz", 2023, VehicleCategory.SEDAN,
                4, 3, "RC-BAL1", "INS-BAL1", LocalDate.now().plusMonths(6), LocalDate.now().plusMonths(6)
        ));
        Ride ride = rideRepository.save(new Ride(
                dp, veh, "DEL", "IGI Airport", "Terminal 3", "Pillar 10",
                "Connaught Place", "Central Delhi", Instant.now().plus(4, ChronoUnit.HOURS),
                3, 3, new BigDecimal("500.00"), "Balance & Refund test ride"
        ));

        // 1. Create booking (Total = 500.00, Advance = 50.00)
        MvcResult bkRes = mockMvc.perform(post("/api/passenger/bookings")
                        .header("Authorization", "Bearer " + passengerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "rideId": %d,
                                  "requestedSeats": 1,
                                  "luggageBagsBooked": 1,
                                  "rideOptionType": "SHARED_POOL",
                                  "idempotencyKey": "e2e-bal-bk-1"
                                }
                                """.formatted(ride.getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING_PAYMENT"))
                .andExpect(jsonPath("$.finalAmount").value(500.00))
                .andExpect(jsonPath("$.advanceAmount").value(50.00))
                .andReturn();
        JsonNode bkJson = objectMapper.readTree(bkRes.getResponse().getContentAsString());
        long bookingId = bkJson.get("bookingId").asLong();
        String bookingRef = bkJson.get("bookingReference").asText();

        // 2. Initiate TWO advance orders prior to capture
        MvcResult init1Res = mockMvc.perform(post("/api/passenger/payments/initiate")
                        .header("Authorization", "Bearer " + passengerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookingId\":" + bookingId + ",\"paymentType\":\"ADVANCE_DEPOSIT\",\"idempotencyKey\":\"e2e-bal-pay-1\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode init1 = objectMapper.readTree(init1Res.getResponse().getContentAsString());

        MvcResult init2Res = mockMvc.perform(post("/api/passenger/payments/initiate")
                        .header("Authorization", "Bearer " + passengerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookingId\":" + bookingId + ",\"paymentType\":\"ADVANCE_DEPOSIT\",\"idempotencyKey\":\"e2e-bal-pay-2\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode init2 = objectMapper.readTree(init2Res.getResponse().getContentAsString());

        // 3. Verify first advance order -> CONFIRMED, Paid = 50.00, Remaining = 450.00
        String sig1 = SandboxPaymentGatewayClient.computeHmacSha256(
                init1.get("gatewayOrderId").asText() + "|pay_bal_1", sandboxSecret
        );
        mockMvc.perform(post("/api/passenger/payments/verify")
                        .header("Authorization", "Bearer " + passengerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "transactionReference": "%s",
                                  "gatewayOrderId": "%s",
                                  "gatewayPaymentId": "pay_bal_1",
                                  "gatewaySignature": "%s"
                                }
                                """.formatted(init1.get("transactionReference").asText(), init1.get("gatewayOrderId").asText(), sig1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CAPTURED"));

        // 4. Attempting to verify second ADVANCE_DEPOSIT order must fail and NOT inflate paidAmount
        String sig2 = SandboxPaymentGatewayClient.computeHmacSha256(
                init2.get("gatewayOrderId").asText() + "|pay_bal_2", sandboxSecret
        );
        mockMvc.perform(post("/api/passenger/payments/verify")
                        .header("Authorization", "Bearer " + passengerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "transactionReference": "%s",
                                  "gatewayOrderId": "%s",
                                  "gatewayPaymentId": "pay_bal_2",
                                  "gatewaySignature": "%s"
                                }
                                """.formatted(init2.get("transactionReference").asText(), init2.get("gatewayOrderId").asText(), sig2)))
                .andExpect(status().isBadRequest());

        // Check consistency across Passenger detail, My Rides list, and Driver bookings
        mockMvc.perform(get("/api/passenger/bookings/" + bookingId)
                        .header("Authorization", "Bearer " + passengerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bookingReference").value(bookingRef))
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.finalAmount").value(500.00))
                .andExpect(jsonPath("$.paidAmount").value(50.00))
                .andExpect(jsonPath("$.remainingAmount").value(450.00));

        mockMvc.perform(get("/api/passenger/bookings")
                        .header("Authorization", "Bearer " + passengerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].bookingReference").value(bookingRef))
                .andExpect(jsonPath("$.content[0].status").value("CONFIRMED"))
                .andExpect(jsonPath("$.content[0].paidAmount").value(50.00))
                .andExpect(jsonPath("$.content[0].remainingAmount").value(450.00));

        mockMvc.perform(get("/api/driver/bookings")
                        .header("Authorization", "Bearer " + driverToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].bookingReference").value(bookingRef))
                .andExpect(jsonPath("$.content[0].status").value("CONFIRMED"))
                .andExpect(jsonPath("$.content[0].remainingAmount").value(450.00));

        // 5. Verify entity remaining balance rule when paid = 250.00 on 500.00 fare -> remaining = 250.00
        Booking partialCheck = bookingRepository.findById(bookingId).orElseThrow();
        partialCheck.recordPaidAmount(new BigDecimal("200.00"));
        assertEquals(new BigDecimal("250.00"), partialCheck.getPaidAmount());
        assertEquals(new BigDecimal("250.00"), partialCheck.getEffectiveRemainingAmount());
        // Reset entity change cleanly via reload check (we don't save partialCheck); test cancellation refund on real 50.00 paid booking
        mockMvc.perform(post("/api/passenger/bookings/" + bookingId + "/cancel")
                        .header("Authorization", "Bearer " + passengerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Passenger plans changed well in advance.\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.booking.bookingReference").value(bookingRef))
                .andExpect(jsonPath("$.booking.status").value("CANCELLED"))
                .andExpect(jsonPath("$.refund.bookingReference").value(bookingRef))
                .andExpect(jsonPath("$.refund.refundAmount").value(25.00))
                .andExpect(jsonPath("$.refund.refundPercentage").value(5.00))
                .andExpect(jsonPath("$.refund.status").value("PROCESSED"));

        mockMvc.perform(get("/api/passenger/bookings/" + bookingId + "/payment")
                        .header("Authorization", "Bearer " + passengerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("PARTIALLY_REFUNDED"));

        mockMvc.perform(get("/api/passenger/bookings")
                        .header("Authorization", "Bearer " + passengerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].bookingReference").value(bookingRef))
                .andExpect(jsonPath("$.content[0].status").value("CANCELLED"));
    }

    @Test
    void excludesUnapprovedDriversPastAndCancelledRidesReturnsNoMatchReasonsAndRecordsDiagnostics() throws Exception {
        String pToken = registerPassengerAndGetToken("p.filters@test.com", "+919800005001");

        // Unapproved driver ride to Whitefield, BLR
        User pendingDriver = userRepository.save(new User(
                "Pending Driver", "drv.pend@test.com", "+919800005002", "hash", UserRole.DRIVER, UserStatus.ACTIVE
        ));
        DriverProfile pendingDp = new DriverProfile(pendingDriver, "KA0120200011111", LocalDate.now().plusYears(3));
        pendingDp = driverProfileRepository.save(pendingDp);
        Vehicle pendingVeh = vehicleRepository.save(new Vehicle(
                pendingDp, "KA01PEN001", "Toyota", "Etios", 2023, VehicleCategory.SEDAN,
                4, 3, "RC-P1", "INS-P1", LocalDate.now().plusMonths(6), LocalDate.now().plusMonths(6)
        ));
        rideRepository.save(new Ride(
                pendingDp, pendingVeh, "BLR", "KIA Bengaluru", "Terminal 2", "Pillar 5",
                "Whitefield, Bengaluru", "Whitefield", Instant.now().plus(3, ChronoUnit.HOURS),
                3, 3, new BigDecimal("500.00"), "Unapproved driver ride"
        ));

        // Approved driver with PAST and CANCELLED rides to Whitefield
        User pastDriver = userRepository.save(new User(
                "Approved Driver", "drv.app@test.com", "+919800005003", "hash", UserRole.DRIVER, UserStatus.ACTIVE
        ));
        DriverProfile appDp = new DriverProfile(pastDriver, "KA0120200022222", LocalDate.now().plusYears(3));
        appDp.approve("Verified", Instant.now());
        appDp = driverProfileRepository.save(appDp);
        Vehicle appVeh = vehicleRepository.save(new Vehicle(
                appDp, "KA01APP002", "Maruti", "Ciaz", 2023, VehicleCategory.SEDAN,
                4, 3, "RC-A1", "INS-A1", LocalDate.now().plusMonths(6), LocalDate.now().plusMonths(6)
        ));
        rideRepository.save(new Ride(
                appDp, appVeh, "BLR", "KIA Bengaluru", "Terminal 2", "Pillar 5",
                "Whitefield", "Bengaluru", Instant.now().minus(2, ChronoUnit.HOURS),
                3, 3, new BigDecimal("480.00"), "Past ride"
        ));
        Ride cancelledRide = rideRepository.save(new Ride(
                appDp, appVeh, "BLR", "KIA Bengaluru", "Terminal 2", "Pillar 5",
                "Whitefield", "Bengaluru", Instant.now().plus(3, ChronoUnit.HOURS),
                3, 3, new BigDecimal("480.00"), "Cancelled ride"
        ));
        cancelledRide.cancelRide("Driver emergency", Instant.now());
        rideRepository.save(cancelledRide);

        String prefTime = Instant.now().plus(3, ChronoUnit.HOURS).toString();
        String matchJson = """
                {
                  "sourceAirportCode": "BLR",
                  "preferredTerminal": "Terminal 2",
                  "destinationName": "White Field",
                  "destinationLocality": "Bengaluru",
                  "preferredDepartureTime": "%s",
                  "maxEarlyMinutes": 20,
                  "maxWaitingMinutes": 60,
                  "requestedSeats": 1,
                  "requiredLuggageBags": 1,
                  "rideOptionType": "SHARED_POOL",
                  "includeAlternatives": false
                }
                """.formatted(prefTime);

        MvcResult res = mockMvc.perform(post("/api/passenger/matches")
                        .header("Authorization", "Bearer " + pToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(matchJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.exactMatchCount").value(0))
                .andExpect(jsonPath("$.alternativeCount").value(0))
                .andExpect(jsonPath("$.matches").isEmpty())
                .andExpect(jsonPath("$.noMatchReasons").isArray())
                .andReturn();

        String body = res.getResponse().getContentAsString();
        assertTrue(body.contains("Driver verification unavailable"));
        assertTrue(!body.contains("totalScheduledRidesExamined")); // Diagnostics must never leak to passenger HTTP response

        var eval = rideMatchingService.evaluateMatchesWithDiagnostics(
                "p.filters@test.com",
                new RideMatchRequest(
                        "BLR", "Terminal 2", null, null, null,
                        "White Field", "Bengaluru", null, null, Instant.parse(prefTime),
                        20, 60, 15.0, 1, 1, RideOptionType.SHARED_POOL,
                        null, false, null, false, 15
                )
        );
        assertTrue(eval.diagnostics().totalScheduledRidesExamined() >= 2);
        assertEquals(0, eval.diagnostics().eligibleRidesReturned());
        assertEquals(1, eval.diagnostics().rejectedDriverEligibility());
    }

    @Test
    void concurrentLastSeatBookingPreventsOverbookingAndInvalidRideIdsRejectedSafely() throws Exception {
        String p1Token = registerPassengerAndGetToken("p.race1@test.com", "+919800006001");
        String p2Token = registerPassengerAndGetToken("p.race2@test.com", "+919800006002");

        // Reserve 2 of 3 seats first so only 1 seat remains on eligibleRide
        mockMvc.perform(post("/api/passenger/bookings")
                        .header("Authorization", "Bearer " + p1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "rideId": %d,
                                  "requestedSeats": 2,
                                  "luggageBagsBooked": 1,
                                  "rideOptionType": "SHARED_POOL",
                                  "idempotencyKey": "race-setup-2seats"
                                }
                                """.formatted(eligibleRide.getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.seatsBooked").value(2));

        // Now two concurrent passengers request the single remaining seat
        String p3Token = registerPassengerAndGetToken("p.race3@test.com", "+919800006003");
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch go = new CountDownLatch(1);

        Future<Integer> f1 = pool.submit(() -> {
            ready.countDown();
            go.await(5, TimeUnit.SECONDS);
            return mockMvc.perform(post("/api/passenger/bookings")
                            .header("Authorization", "Bearer " + p2Token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {
                                      "rideId": %d,
                                      "requestedSeats": 1,
                                      "luggageBagsBooked": 1,
                                      "rideOptionType": "SHARED_POOL",
                                      "idempotencyKey": "race-last-p2"
                                    }
                                    """.formatted(eligibleRide.getId())))
                    .andReturn().getResponse().getStatus();
        });

        Future<Integer> f2 = pool.submit(() -> {
            ready.countDown();
            go.await(5, TimeUnit.SECONDS);
            return mockMvc.perform(post("/api/passenger/bookings")
                            .header("Authorization", "Bearer " + p3Token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {
                                      "rideId": %d,
                                      "requestedSeats": 1,
                                      "luggageBagsBooked": 1,
                                      "rideOptionType": "SHARED_POOL",
                                      "idempotencyKey": "race-last-p3"
                                    }
                                    """.formatted(eligibleRide.getId())))
                    .andReturn().getResponse().getStatus();
        });

        assertTrue(ready.await(5, TimeUnit.SECONDS));
        go.countDown();
        int s1 = f1.get(10, TimeUnit.SECONDS);
        int s2 = f2.get(10, TimeUnit.SECONDS);
        pool.shutdownNow();

        List<Integer> statuses = List.of(s1, s2);
        assertEquals(1, statuses.stream().filter(s -> s == 201).count(), "Statuses were: " + statuses);
        assertEquals(1, statuses.stream().filter(s -> s != 201).count(), "Statuses were: " + statuses);

        Ride finalRide = rideRepository.findById(eligibleRide.getId()).orElseThrow();
        assertEquals(0, finalRide.getAvailableSeats());
        assertEquals(RideStatus.FULL, finalRide.getStatus());

        // Invalid & missing ride IDs are safely rejected
        mockMvc.perform(post("/api/passenger/bookings")
                        .header("Authorization", "Bearer " + p1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "rideId": 0,
                                  "requestedSeats": 1,
                                  "luggageBagsBooked": 0,
                                  "rideOptionType": "SHARED_POOL",
                                  "idempotencyKey": "invalid-ride-zero"
                                }
                                """))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/passenger/bookings")
                        .header("Authorization", "Bearer " + p1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "rideId": 999999,
                                  "requestedSeats": 1,
                                  "luggageBagsBooked": 0,
                                  "rideOptionType": "SHARED_POOL",
                                  "idempotencyKey": "missing-ride-999999"
                                }
                                """))
                .andExpect(status().isNotFound());
    }

    @Test
    void multipleSharedPoolPassengersReserveSeatsIndependentlyWithAccurateSplitAndDriverVisibility() throws Exception {
        String p1Token = registerPassengerAndGetToken("p.multi1@test.com", "+919800007001");
        String p2Token = registerPassengerAndGetToken("p.multi2@test.com", "+919800007002");

        MvcResult b1 = mockMvc.perform(post("/api/passenger/bookings")
                        .header("Authorization", "Bearer " + p1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "rideId": %d,
                                  "requestedSeats": 1,
                                  "luggageBagsBooked": 1,
                                  "rideOptionType": "SHARED_POOL",
                                  "idempotencyKey": "multi-shared-1"
                                }
                                """.formatted(eligibleRide.getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.seatsBooked").value(1))
                .andExpect(jsonPath("$.finalAmount").value(500.00))
                .andExpect(jsonPath("$.advanceAmount").value(50.00))
                .andExpect(jsonPath("$.remainingAmount").value(450.00))
                .andReturn();

        MvcResult b2 = mockMvc.perform(post("/api/passenger/bookings")
                        .header("Authorization", "Bearer " + p2Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "rideId": %d,
                                  "requestedSeats": 2,
                                  "luggageBagsBooked": 1,
                                  "rideOptionType": "SHARED_POOL",
                                  "idempotencyKey": "multi-shared-2"
                                }
                                """.formatted(eligibleRide.getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.seatsBooked").value(2))
                .andExpect(jsonPath("$.finalAmount").value(1000.00))
                .andExpect(jsonPath("$.advanceAmount").value(100.00))
                .andExpect(jsonPath("$.remainingAmount").value(900.00))
                .andReturn();

        Ride updated = rideRepository.findByIdWithDetails(eligibleRide.getId()).orElseThrow();
        assertEquals(0, updated.getAvailableSeats());
        assertEquals(RideStatus.FULL, updated.getStatus());

        User driverUser = updated.getDriverProfile().getUser();
        String driverToken = jwtService.generateAccessToken(driverUser);
        mockMvc.perform(get("/api/driver/bookings")
                        .header("Authorization", "Bearer " + driverToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2));
    }

    private String registerPassengerAndGetToken(String email, String phone) throws Exception {
        String payload = """
                {
                  "fullName": "E2E Passenger",
                  "email": "%s",
                  "phoneNumber": "%s",
                  "password": "Password@123"
                }
                """.formatted(email, phone);
        MvcResult res = mockMvc.perform(post("/api/auth/register/passenger")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("accessToken").asText();
    }
}
