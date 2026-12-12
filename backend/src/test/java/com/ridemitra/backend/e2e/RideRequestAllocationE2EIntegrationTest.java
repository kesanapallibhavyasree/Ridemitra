package com.ridemitra.backend.e2e;

import com.ridemitra.backend.entity.DriverProfile;
import com.ridemitra.backend.entity.Refund;
import com.ridemitra.backend.entity.RideRequest;
import com.ridemitra.backend.entity.User;
import com.ridemitra.backend.entity.Vehicle;
import com.ridemitra.backend.entity.enums.RefundStatus;
import com.ridemitra.backend.entity.enums.RideOptionType;
import com.ridemitra.backend.entity.enums.RideRequestStatus;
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
import com.ridemitra.backend.service.JwtService;
import com.ridemitra.backend.service.RideRequestService;
import com.ridemitra.backend.service.SandboxPaymentGatewayClient;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.util.ReflectionTestUtils;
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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end integration tests for Path 2 (on-demand RideRequest allocation when
 * no scheduled ride matches), payment capture before driver dispatch, single-driver
 * pessimistic locking race, timeout automatic full refund, passenger cancellation,
 * and shared/solo pricing accuracy.
 */
@SpringBootTest
@ActiveProfiles("jpa-test")
class RideRequestAllocationE2EIntegrationTest {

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
    private RideRequestRejectionRepository rejectionRepository;

    @Autowired
    private RideRequestRepository rideRequestRepository;

    @Autowired
    private RefreshTokenRepository refreshTokenRepository;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private RideRequestService rideRequestService;

    @Value("${app.payment.sandbox.hmac-secret:ridemitra-sandbox-hmac-dev-key}")
    private String sandboxSecret;

    private MockMvc mockMvc;

    private User approvedDriverUser1;
    private DriverProfile approvedDriverProfile1;
    private String approvedDriver1Token;

    private User approvedDriverUser2;
    private DriverProfile approvedDriverProfile2;
    private String approvedDriver2Token;

    private User unapprovedDriverUser;
    private String unapprovedDriverToken;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();

        rejectionRepository.deleteAll();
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

        approvedDriverUser1 = userRepository.save(new User(
                "Vikram Approved1", "v1.alloc@test.com", "+919811100001", "hash", UserRole.DRIVER, UserStatus.ACTIVE
        ));
        approvedDriverProfile1 = new DriverProfile(approvedDriverUser1, "DL0120201111001", LocalDate.now().plusYears(3));
        approvedDriverProfile1.approve("Verified", Instant.now());
        approvedDriverProfile1.setAvailable(true);
        approvedDriverProfile1 = driverProfileRepository.save(approvedDriverProfile1);
        vehicleRepository.save(new Vehicle(
                approvedDriverProfile1, "DL01ALL001", "Maruti", "Dzire", 2023, VehicleCategory.SEDAN,
                4, 4, "RC-A1", "INS-A1", LocalDate.now().plusMonths(6), LocalDate.now().plusMonths(6)
        ));
        approvedDriver1Token = jwtService.generateAccessToken(approvedDriverUser1);

        approvedDriverUser2 = userRepository.save(new User(
                "Karan Approved2", "k2.alloc@test.com", "+919811100002", "hash", UserRole.DRIVER, UserStatus.ACTIVE
        ));
        approvedDriverProfile2 = new DriverProfile(approvedDriverUser2, "DL0120201111002", LocalDate.now().plusYears(3));
        approvedDriverProfile2.approve("Verified", Instant.now());
        approvedDriverProfile2 = driverProfileRepository.save(approvedDriverProfile2);
        vehicleRepository.save(new Vehicle(
                approvedDriverProfile2, "DL01ALL002", "Honda", "City", 2023, VehicleCategory.SEDAN,
                4, 4, "RC-A2", "INS-A2", LocalDate.now().plusMonths(6), LocalDate.now().plusMonths(6)
        ));
        approvedDriver2Token = jwtService.generateAccessToken(approvedDriverUser2);

        unapprovedDriverUser = userRepository.save(new User(
                "Pending Unapproved", "unapp.alloc@test.com", "+919811100003", "hash", UserRole.DRIVER, UserStatus.ACTIVE
        ));
        DriverProfile unapprovedDp = new DriverProfile(unapprovedDriverUser, "DL0120201111003", LocalDate.now().plusYears(3));
        unapprovedDp = driverProfileRepository.save(unapprovedDp);
        vehicleRepository.save(new Vehicle(
                unapprovedDp, "DL01UNP003", "Tata", "Tigor", 2023, VehicleCategory.SEDAN,
                4, 3, "RC-U3", "INS-U3", LocalDate.now().plusMonths(6), LocalDate.now().plusMonths(6)
        ));
        unapprovedDriverToken = jwtService.generateAccessToken(unapprovedDriverUser);
    }

    @AfterEach
    void cleanUp() {
        rejectionRepository.deleteAll();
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
    }

    @Test
    void fullPath2FlowCreatePayAdvanceDriverAcceptsAndVisibilityAcrossPortals() throws Exception {
        String pToken = registerPassengerAndGetToken("p.path2@test.com", "+919811100010");
        String futureDep = Instant.now().plus(4, ChronoUnit.HOURS).toString();

        // 1 & 2. Create Path 2 Shared RideRequest -> persisted as DRIVER_ALLOCATION_PENDING & unpaid
        MvcResult createRes = mockMvc.perform(post("/api/passenger/ride-requests")
                        .header("Authorization", "Bearer " + pToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "sourceAirportCode": "DEL",
                                  "sourceAirportName": "Indira Gandhi International Airport",
                                  "pickupTerminal": "Terminal 3",
                                  "pickupPillar": "Pillar 14B",
                                  "destinationName": "DLF Cyber City",
                                  "destinationLocality": "Gurugram",
                                  "estimatedDistanceKm": 14.5,
                                  "estimatedDurationMinutes": 24,
                                  "departureTime": "%s",
                                  "rideOptionType": "SHARED_POOL",
                                  "requestedSeats": 1,
                                  "sharingPassengerCount": 2,
                                  "requiredLuggageBags": 1,
                                  "idempotencyKey": "req-e2e-path2-01"
                                }
                                """.formatted(futureDep)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("DRIVER_ALLOCATION_PENDING"))
                .andExpect(jsonPath("$.advancePaid").value(false))
                .andExpect(jsonPath("$.assignedDriverName").doesNotExist())
                .andReturn();

        JsonNode reqJson = objectMapper.readTree(createRes.getResponse().getContentAsString());
        long requestId = reqJson.get("rideRequestId").asLong();
        String reqRef = reqJson.get("requestReference").asText();
        assertTrue(reqRef.startsWith("REQ-RM-"));

        // Before paying 10% advance, drivers must NOT see or accept the unpaid request
        mockMvc.perform(get("/api/driver/ride-requests")
                        .header("Authorization", "Bearer " + approvedDriver1Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());
        mockMvc.perform(post("/api/driver/ride-requests/" + requestId + "/accept")
                        .header("Authorization", "Bearer " + approvedDriver1Token))
                .andExpect(status().isBadRequest());

        // 3. Initiate 10% advance payment
        MvcResult payInitRes = mockMvc.perform(post("/api/passenger/ride-requests/" + requestId + "/payments/initiate")
                        .header("Authorization", "Bearer " + pToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"idempotencyKey\":\"pay-req-e2e-01\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("INITIATED"))
                .andReturn();
        JsonNode payJson = objectMapper.readTree(payInitRes.getResponse().getContentAsString());

        // 5. Failed HMAC verification must NOT mark request as paid
        mockMvc.perform(post("/api/passenger/payments/verify")
                        .header("Authorization", "Bearer " + pToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "transactionReference": "%s",
                                  "gatewayOrderId": "%s",
                                  "gatewayPaymentId": "pay_req_bad_1",
                                  "gatewaySignature": "bad_hmac"
                                }
                                """.formatted(payJson.get("transactionReference").asText(), payJson.get("gatewayOrderId").asText())))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/passenger/ride-requests/" + requestId)
                        .header("Authorization", "Bearer " + pToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.advancePaid").value(false))
                .andExpect(jsonPath("$.status").value("DRIVER_ALLOCATION_PENDING"));

        // 4. Initiate retry order & verify with valid HMAC -> advancePaid=true, still DRIVER_ALLOCATION_PENDING (no assigned driver!)
        MvcResult payInit2Res = mockMvc.perform(post("/api/passenger/ride-requests/" + requestId + "/payments/initiate")
                        .header("Authorization", "Bearer " + pToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"idempotencyKey\":\"pay-req-e2e-02\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode pay2 = objectMapper.readTree(payInit2Res.getResponse().getContentAsString());
        String sig2 = SandboxPaymentGatewayClient.computeHmacSha256(
                pay2.get("gatewayOrderId").asText() + "|pay_req_ok_1", sandboxSecret
        );
        mockMvc.perform(post("/api/passenger/payments/verify")
                        .header("Authorization", "Bearer " + pToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "transactionReference": "%s",
                                  "gatewayOrderId": "%s",
                                  "gatewayPaymentId": "pay_req_ok_1",
                                  "gatewaySignature": "%s"
                                }
                                """.formatted(pay2.get("transactionReference").asText(), pay2.get("gatewayOrderId").asText(), sig2)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CAPTURED"));

        mockMvc.perform(get("/api/passenger/ride-requests/" + requestId)
                        .header("Authorization", "Bearer " + pToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.advancePaid").value(true))
                .andExpect(jsonPath("$.status").value("DRIVER_ALLOCATION_PENDING"))
                .andExpect(jsonPath("$.assignedDriverName").doesNotExist());

        // 6 & 7. Approved driver sees ranked request; unapproved driver sees empty & is forbidden from accepting
        mockMvc.perform(get("/api/driver/ride-requests")
                        .header("Authorization", "Bearer " + approvedDriver1Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].rideRequestId").value(requestId))
                .andExpect(jsonPath("$[0].advancePaid").value(true))
                .andExpect(jsonPath("$[0].status").value("DRIVER_ALLOCATION_PENDING"));

        mockMvc.perform(get("/api/driver/ride-requests")
                        .header("Authorization", "Bearer " + unapprovedDriverToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());
        mockMvc.perform(post("/api/driver/ride-requests/" + requestId + "/accept")
                        .header("Authorization", "Bearer " + unapprovedDriverToken))
                .andExpect(status().isForbidden());

        // Driver 2 rejects -> removed from Driver 2's list, still visible to Driver 1
        mockMvc.perform(post("/api/driver/ride-requests/" + requestId + "/reject")
                        .header("Authorization", "Bearer " + approvedDriver2Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Schedule clash\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/driver/ride-requests")
                        .header("Authorization", "Bearer " + approvedDriver2Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());

        // 8. Driver 1 accepts -> converted into CONFIRMED Booking
        mockMvc.perform(post("/api/driver/ride-requests/" + requestId + "/accept")
                        .header("Authorization", "Bearer " + approvedDriver1Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.passengerPhone").value("+919811100010"));

        // 10. Passenger sees assigned driver details + converted Booking in My Rides
        mockMvc.perform(get("/api/passenger/ride-requests/" + requestId)
                        .header("Authorization", "Bearer " + pToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ASSIGNED"))
                .andExpect(jsonPath("$.assignedDriverName").value("Vikram Approved1"))
                .andExpect(jsonPath("$.assignedVehicleRegistration").value("DL01ALL001"))
                .andExpect(jsonPath("$.convertedBookingReference").isString());

        mockMvc.perform(get("/api/passenger/bookings")
                        .header("Authorization", "Bearer " + pToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].status").value("CONFIRMED"))
                .andExpect(jsonPath("$.content[0].driverName").value("Vikram Approved1"));

        // 11. Driver 1 sees passenger in Bookings; Driver 2 sees empty
        mockMvc.perform(get("/api/driver/bookings")
                        .header("Authorization", "Bearer " + approvedDriver1Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].status").value("CONFIRMED"))
                .andExpect(jsonPath("$.content[0].passengerName").value("Alloc Test Passenger"));

        mockMvc.perform(get("/api/driver/bookings")
                        .header("Authorization", "Bearer " + approvedDriver2Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isEmpty());
    }

    @Test
    void simultaneousDriverAcceptanceAllowsOnlyOneAndTimeoutIssuesNonDuplicateRefund() throws Exception {
        String pToken = registerPassengerAndGetToken("p.race.req@test.com", "+919811100020");
        String futureDep = Instant.now().plus(5, ChronoUnit.HOURS).toString();

        // Request 1: concurrent acceptance race between Driver 1 and Driver 2
        long reqId1 = createAndPayRequest(pToken, "req-race-1", "pay-race-1", "pay_race_gw_1", "SOLO_RIDE", 1, null, futureDep);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch go = new CountDownLatch(1);
        Future<Integer> f1 = pool.submit(() -> {
            ready.countDown();
            go.await(5, TimeUnit.SECONDS);
            return mockMvc.perform(post("/api/driver/ride-requests/" + reqId1 + "/accept")
                            .header("Authorization", "Bearer " + approvedDriver1Token))
                    .andReturn().getResponse().getStatus();
        });
        Future<Integer> f2 = pool.submit(() -> {
            ready.countDown();
            go.await(5, TimeUnit.SECONDS);
            return mockMvc.perform(post("/api/driver/ride-requests/" + reqId1 + "/accept")
                            .header("Authorization", "Bearer " + approvedDriver2Token))
                    .andReturn().getResponse().getStatus();
        });
        assertTrue(ready.await(5, TimeUnit.SECONDS));
        go.countDown();
        List<Integer> statuses = List.of(f1.get(10, TimeUnit.SECONDS), f2.get(10, TimeUnit.SECONDS));
        pool.shutdownNow();

        assertEquals(1, statuses.stream().filter(s -> s == 200).count(), "Statuses: " + statuses);
        assertEquals(1, statuses.stream().filter(s -> s != 200).count(), "Statuses: " + statuses);

        // Request 2: no driver accepts -> allocation deadline timeout -> automatic 100% refund & no duplicate refund
        long reqId2 = createAndPayRequest(pToken, "req-timeout-2", "pay-timeout-2", "pay_timeout_gw_2", "SHARED_POOL", 1, 3, futureDep);
        RideRequest timedOut = rideRequestRepository.findById(reqId2).orElseThrow();
        ReflectionTestUtils.setField(timedOut, "allocationExpiresAt", Instant.now().minus(1, ChronoUnit.MINUTES));
        rideRequestRepository.saveAndFlush(timedOut);

        assertEquals(1, rideRequestService.expireOverdueRideRequests());
        // Calling scheduler expiry again must be idempotent (0 new expirations, no duplicate refund)
        assertEquals(0, rideRequestService.expireOverdueRideRequests());

        RideRequest afterTimeout = rideRequestRepository.findById(reqId2).orElseThrow();
        assertEquals(RideRequestStatus.EXPIRED_NO_DRIVER, afterTimeout.getStatus());
        assertNull(afterTimeout.getAssignedDriverProfile());

        Refund timeoutRefund = refundRepository.findByRideRequestIdWithDetails(reqId2).orElseThrow();
        assertEquals(RefundStatus.PROCESSED, timeoutRefund.getStatus());
        assertEquals(0, new BigDecimal("100.00").compareTo(timeoutRefund.getRefundPercentage()));
        assertEquals(0, afterTimeout.getPaidAmount().compareTo(timeoutRefund.getRefundAmount()));

        mockMvc.perform(get("/api/passenger/ride-requests/" + reqId2 + "/refund")
                        .header("Authorization", "Bearer " + pToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PROCESSED"))
                .andExpect(jsonPath("$.refundPercentage").value(100.00));
    }

    @Test
    void passengerCancellationAndSharedAndSoloPricingRulesWorkAccurately() throws Exception {
        // Verify Shared ₹845.00 exact arithmetic via calculateAuthoritativePricing:
        // Choose distanceKm & durationMinutes so BASE(100) + dist*16.5 + mins*2 + DEL_TOLL(120) = 845.00
        // dist = 30.00 -> 495.00, mins = 65 -> 130.00 -> 100 + 495 + 130 + 120 = 845.00!
        var pShared2 = rideRequestService.calculateAuthoritativePricing(
                "DEL", new BigDecimal("30.00"), 65, RideOptionType.SHARED_POOL, 1, 2
        );
        assertEquals(new BigDecimal("422.50"), pShared2.unitFare());
        assertEquals(new BigDecimal("422.50"), pShared2.finalAmount());
        assertEquals(new BigDecimal("42.25"), pShared2.advanceAmount());
        assertEquals(new BigDecimal("380.25"), pShared2.remainingAmount());

        var pShared3 = rideRequestService.calculateAuthoritativePricing(
                "DEL", new BigDecimal("30.00"), 65, RideOptionType.SHARED_POOL, 1, 3
        );
        assertEquals(new BigDecimal("281.67"), pShared3.unitFare());
        assertEquals(new BigDecimal("28.17"), pShared3.advanceAmount());

        // Verify SOLO10 applies 10% off full ₹845 cab once (never divided by passengers)
        var pSolo = rideRequestService.calculateAuthoritativePricing(
                "DEL", new BigDecimal("30.00"), 65, RideOptionType.SOLO_RIDE, 2, null
        );
        assertEquals(new BigDecimal("845.00"), pSolo.originalAmount());
        assertEquals("SOLO10", pSolo.discountCode());
        assertEquals(new BigDecimal("84.50"), pSolo.discountAmount());
        assertEquals(new BigDecimal("760.50"), pSolo.finalAmount());
        assertEquals(new BigDecimal("76.05"), pSolo.advanceAmount());
        assertEquals(new BigDecimal("684.45"), pSolo.remainingAmount());

        // Passenger cancels paid request >60m before departure -> 5% cancellation refund policy applies
        String pToken = registerPassengerAndGetToken("p.cancel.req@test.com", "+919811100030");
        String futureDep = Instant.now().plus(4, ChronoUnit.HOURS).toString();
        long reqId = createAndPayRequest(pToken, "req-cancel-1", "pay-cancel-1", "pay_cancel_gw_1", "SOLO_RIDE", 1, null, futureDep);

        RideRequest paidReq = rideRequestRepository.findById(reqId).orElseThrow();
        assertEquals("SOLO10", paidReq.getDiscountCode());
        assertEquals(RideRequestStatus.DRIVER_ALLOCATION_PENDING, paidReq.getStatus());

        mockMvc.perform(post("/api/passenger/ride-requests/" + reqId + "/cancel")
                        .header("Authorization", "Bearer " + pToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Passenger travel plans changed before driver allocation.\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rideRequest.status").value("CANCELLED"))
                .andExpect(jsonPath("$.refund.status").value("PROCESSED"))
                .andExpect(jsonPath("$.refund.refundPercentage").value(5.00));

        RideRequest cancelled = rideRequestRepository.findById(reqId).orElseThrow();
        assertEquals(RideRequestStatus.CANCELLED, cancelled.getStatus());
        assertNotNull(refundRepository.findByRideRequestIdWithDetails(reqId).orElse(null));
    }

    private long createAndPayRequest(
            String passengerToken,
            String reqIdemKey,
            String payIdemKey,
            String gwPayId,
            String optionType,
            int seats,
            Integer sharingCount,
            String departureIso
    ) throws Exception {
        String sharingField = sharingCount != null ? "\"sharingPassengerCount\": " + sharingCount + "," : "";
        MvcResult createRes = mockMvc.perform(post("/api/passenger/ride-requests")
                        .header("Authorization", "Bearer " + passengerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "sourceAirportCode": "DEL",
                                  "pickupTerminal": "Terminal 3",
                                  "destinationName": "Connaught Place",
                                  "destinationLocality": "New Delhi",
                                  "estimatedDistanceKm": 18.2,
                                  "estimatedDurationMinutes": 35,
                                  "departureTime": "%s",
                                  "rideOptionType": "%s",
                                  "requestedSeats": %d,
                                  %s
                                  "requiredLuggageBags": 1,
                                  "idempotencyKey": "%s"
                                }
                                """.formatted(departureIso, optionType, seats, sharingField, reqIdemKey)))
                .andExpect(status().isCreated())
                .andReturn();
        long reqId = objectMapper.readTree(createRes.getResponse().getContentAsString()).get("rideRequestId").asLong();

        MvcResult payInitRes = mockMvc.perform(post("/api/passenger/ride-requests/" + reqId + "/payments/initiate")
                        .header("Authorization", "Bearer " + passengerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"idempotencyKey\":\"" + payIdemKey + "\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode pNode = objectMapper.readTree(payInitRes.getResponse().getContentAsString());
        String sig = SandboxPaymentGatewayClient.computeHmacSha256(
                pNode.get("gatewayOrderId").asText() + "|" + gwPayId, sandboxSecret
        );
        mockMvc.perform(post("/api/passenger/payments/verify")
                        .header("Authorization", "Bearer " + passengerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "transactionReference": "%s",
                                  "gatewayOrderId": "%s",
                                  "gatewayPaymentId": "%s",
                                  "gatewaySignature": "%s"
                                }
                                """.formatted(pNode.get("transactionReference").asText(), pNode.get("gatewayOrderId").asText(), gwPayId, sig)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CAPTURED"));
        return reqId;
    }

    private String registerPassengerAndGetToken(String email, String phone) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/auth/register/passenger")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Alloc Test Passenger",
                                  "email": "%s",
                                  "phoneNumber": "%s",
                                  "password": "Password@123"
                                }
                                """.formatted(email, phone)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("accessToken").asText();
    }
}
