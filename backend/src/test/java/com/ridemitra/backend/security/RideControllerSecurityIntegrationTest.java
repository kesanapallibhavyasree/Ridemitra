package com.ridemitra.backend.security;

import com.ridemitra.backend.entity.DriverProfile;
import com.ridemitra.backend.entity.Ride;
import com.ridemitra.backend.entity.User;
import com.ridemitra.backend.entity.Vehicle;
import com.ridemitra.backend.entity.enums.DriverVerificationStatus;
import com.ridemitra.backend.entity.enums.RideStatus;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class RideControllerSecurityIntegrationTest {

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

    private User driverUser;
    private User pendingDriverUser;
    private User passengerUser;
    private DriverProfile driverProfile;
    private DriverProfile pendingDriverProfile;
    private Vehicle vehicle;
    private Ride ride;

    private String driverJwt;
    private String pendingDriverJwt;
    private String passengerJwt;

    @BeforeEach
    void setUp() {
        driverUser = new User("Rajesh Kumar", "driver@test.com", "+919870000010", "bcrypt_driver_secret", UserRole.DRIVER, UserStatus.ACTIVE);
        ReflectionTestUtils.setField(driverUser, "id", 10L);

        driverProfile = new DriverProfile(driverUser, "DL0120210001234", LocalDate.now().plusYears(3));
        driverProfile.setPanNumber("ABCDE1234F");
        driverProfile.approve("Verified", Instant.now());
        ReflectionTestUtils.setField(driverProfile, "id", 100L);

        vehicle = new Vehicle(
                driverProfile,
                "DL01AB1234",
                "Maruti Suzuki",
                "Dzire",
                2023,
                VehicleCategory.SEDAN,
                4, // N-1 = 3
                3,
                "RC112233",
                "INS-2026",
                LocalDate.now().plusMonths(8),
                LocalDate.now().plusMonths(6)
        );
        ReflectionTestUtils.setField(vehicle, "id", 200L);

        pendingDriverUser = new User("Pending Driver", "pending@test.com", "+919870000011", "hash", UserRole.DRIVER, UserStatus.PENDING);
        ReflectionTestUtils.setField(pendingDriverUser, "id", 11L);
        pendingDriverProfile = new DriverProfile(pendingDriverUser, "DL0120210009999", LocalDate.now().plusYears(3));
        ReflectionTestUtils.setField(pendingDriverProfile, "id", 101L);

        passengerUser = new User("Sneha Patel", "passenger@test.com", "+919870000012", "bcrypt_passenger_secret", UserRole.PASSENGER, UserStatus.ACTIVE);
        ReflectionTestUtils.setField(passengerUser, "id", 12L);

        ride = new Ride(
                driverProfile,
                vehicle,
                "DEL",
                "IGI Airport",
                "Terminal 3",
                "T3 Pillar 14B",
                "DLF Cyber City",
                "Gurugram",
                Instant.now().plus(2, ChronoUnit.HOURS),
                3,
                2,
                new BigDecimal("540.00"),
                "AC on"
        );
        ReflectionTestUtils.setField(ride, "id", 500L);

        when(userRepository.findByEmail("driver@test.com")).thenReturn(Optional.of(driverUser));
        when(userRepository.findByEmail("pending@test.com")).thenReturn(Optional.of(pendingDriverUser));
        when(userRepository.findByEmail("passenger@test.com")).thenReturn(Optional.of(passengerUser));
        when(driverProfileRepository.findByUserId(10L)).thenReturn(Optional.of(driverProfile));
        when(driverProfileRepository.findByUserId(11L)).thenReturn(Optional.of(pendingDriverProfile));
        when(vehicleRepository.findByDriverProfileId(100L)).thenReturn(Optional.of(vehicle));

        driverJwt = jwtService.generateAccessToken(driverUser);
        pendingDriverJwt = jwtService.generateAccessToken(pendingDriverUser);
        passengerJwt = jwtService.generateAccessToken(passengerUser);
    }

    @Test
    void enforcesAuthenticationAndRoleSeparationOnRideEndpoints() throws Exception {
        mockMvc.perform(get("/api/driver/rides")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/passenger/rides/search")).andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/driver/rides")
                        .header("Authorization", "Bearer " + passengerJwt))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/passenger/rides/search")
                        .header("Authorization", "Bearer " + driverJwt))
                .andExpect(status().isForbidden());
    }

    @Test
    void createsRideForEligibleDriverAndRejectsPendingDriverAndInvalidCapacity() throws Exception {
        String futureDeparture = Instant.now().plus(3, ChronoUnit.HOURS).toString();
        String validPayload = String.format("""
                {
                    "sourceAirportCode": "DEL",
                    "sourceAirportName": "IGI Airport",
                    "pickupTerminal": "Terminal 3",
                    "pickupPillar": "Pillar 14B",
                    "destinationName": "DLF Cyber City",
                    "destinationLocality": "Gurugram",
                    "departureTime": "%s",
                    "totalOfferedSeats": 3,
                    "availableLuggageBags": 2,
                    "farePerPassenger": 540.00,
                    "rideNotes": "Luggage friendly"
                }
                """, futureDeparture);

        when(rideRepository.save(any(Ride.class))).thenAnswer(inv -> {
            Ride saved = inv.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 501L);
            return saved;
        });

        mockMvc.perform(post("/api/driver/rides")
                        .header("Authorization", "Bearer " + driverJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validPayload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.rideId").value(501))
                .andExpect(jsonPath("$.availableSeats").value(3))
                .andExpect(jsonPath("$.status").value("SCHEDULED"));

        // Unapproved driver must receive 403 Forbidden
        mockMvc.perform(post("/api/driver/rides")
                        .header("Authorization", "Bearer " + pendingDriverJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validPayload))
                .andExpect(status().isForbidden());

        // Exceeding N-1 capacity (4 > 3) returns 400 Bad Request
        String overCapacityPayload = String.format("""
                {
                    "sourceAirportCode": "DEL",
                    "pickupTerminal": "Terminal 3",
                    "destinationName": "DLF Cyber City",
                    "destinationLocality": "Gurugram",
                    "departureTime": "%s",
                    "totalOfferedSeats": 4,
                    "availableLuggageBags": 2,
                    "farePerPassenger": 540.00
                }
                """, futureDeparture);

        mockMvc.perform(post("/api/driver/rides")
                        .header("Authorization", "Bearer " + driverJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(overCapacityPayload))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("N-1 capacity")));
    }

    @Test
    void managesSeatsStatusTransitionsAndCancellationThroughRestEndpoints() throws Exception {
        when(rideRepository.findByIdWithDetails(500L)).thenReturn(Optional.of(ride));
        when(rideRepository.save(any(Ride.class))).thenAnswer(inv -> inv.getArgument(0));

        mockMvc.perform(patch("/api/driver/rides/500/seats")
                        .header("Authorization", "Bearer " + driverJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"totalOfferedSeats\":2}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalOfferedSeats").value(2))
                .andExpect(jsonPath("$.availableSeats").value(2));

        mockMvc.perform(post("/api/driver/rides/500/cancel")
                        .header("Authorization", "Bearer " + driverJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"short\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.reason").exists());

        mockMvc.perform(post("/api/driver/rides/500/cancel")
                        .header("Authorization", "Bearer " + driverJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Unexpected flight schedule change.\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        // Further seat edits after CANCELLED must fail with 400
        mockMvc.perform(patch("/api/driver/rides/500/seats")
                        .header("Authorization", "Bearer " + driverJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"totalOfferedSeats\":1}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void passengerSearchesEligibleRidesWithoutExposingSensitiveDriverData() throws Exception {
        when(rideRepository.searchEligibleRides(
                any(RideStatus.class),
                anyInt(),
                any(Instant.class),
                any(),
                any(UserStatus.class),
                any(DriverVerificationStatus.class),
                any(LocalDate.class),
                anyBoolean(),
                any(),
                anyBoolean(),
                any(),
                any(),
                any(),
                any(Pageable.class)
        )).thenReturn(new PageImpl<>(List.of(ride)));

        mockMvc.perform(get("/api/passenger/rides/search")
                        .param("airportCode", "DEL")
                        .param("destination", "Cyber")
                        .param("minSeats", "1")
                        .header("Authorization", "Bearer " + passengerJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].rideId").value(500))
                .andExpect(jsonPath("$.content[0].driverName").value("Rajesh Kumar"))
                .andExpect(content().string(not(containsString("bcrypt_driver_secret"))))
                .andExpect(content().string(not(containsString("ABCDE1234F"))));
    }

    @Test
    void passengerGetsEligibleRideDetailsReceivesNotFoundForUnavailableAndSeesPagination() throws Exception {
        when(rideRepository.findByIdWithDetails(500L)).thenReturn(Optional.of(ride));
        when(rideRepository.findByIdWithDetails(999L)).thenReturn(Optional.empty());

        // Unauthenticated and wrong-role access on single-ride lookup
        mockMvc.perform(get("/api/passenger/rides/500")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/passenger/rides/500")
                        .header("Authorization", "Bearer " + driverJwt))
                .andExpect(status().isForbidden());

        // Eligible SCHEDULED ride succeeds
        mockMvc.perform(get("/api/passenger/rides/500")
                        .header("Authorization", "Bearer " + passengerJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rideId").value(500))
                .andExpect(jsonPath("$.status").value("SCHEDULED"))
                .andExpect(content().string(not(containsString("bcrypt_driver_secret"))))
                .andExpect(content().string(not(containsString("ABCDE1234F"))));

        // Non-existent ride returns 404
        mockMvc.perform(get("/api/passenger/rides/999")
                        .header("Authorization", "Bearer " + passengerJwt))
                .andExpect(status().isNotFound());

        // COMPLETED ride returns 404 to passengers
        ride.startRide(Instant.now());
        ride.completeRide(Instant.now());
        mockMvc.perform(get("/api/passenger/rides/500")
                        .header("Authorization", "Bearer " + passengerJwt))
                .andExpect(status().isNotFound());

        // Pagination metadata returned cleanly on search
        when(rideRepository.searchEligibleRides(
                any(RideStatus.class),
                anyInt(),
                any(Instant.class),
                any(),
                any(UserStatus.class),
                any(DriverVerificationStatus.class),
                any(LocalDate.class),
                anyBoolean(),
                any(),
                anyBoolean(),
                any(),
                any(),
                any(),
                any(Pageable.class)
        )).thenReturn(new PageImpl<>(List.of(ride), PageRequest.of(0, 1), 3));

        mockMvc.perform(get("/api/passenger/rides/search")
                        .param("page", "0")
                        .param("size", "1")
                        .header("Authorization", "Bearer " + passengerJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(1))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(3))
                .andExpect(jsonPath("$.first").value(true))
                .andExpect(jsonPath("$.last").value(false));
    }

    @Test
    void driverListsRetrievesUpdatesAndTransitionsRideStatus() throws Exception {
        when(rideRepository.findDriverRidesFiltered(any(), any(), any(), any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(ride)));
        when(rideRepository.findByIdWithDetails(500L)).thenReturn(Optional.of(ride));
        when(rideRepository.save(any(Ride.class))).thenAnswer(inv -> inv.getArgument(0));

        // List driver rides
        mockMvc.perform(get("/api/driver/rides")
                        .header("Authorization", "Bearer " + driverJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].rideId").value(500));

        // Get single driver ride
        mockMvc.perform(get("/api/driver/rides/500")
                        .header("Authorization", "Bearer " + driverJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rideId").value(500))
                .andExpect(jsonPath("$.status").value("SCHEDULED"));

        // Update ride details
        mockMvc.perform(put("/api/driver/rides/500")
                        .header("Authorization", "Bearer " + driverJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"pickupPillar\":\"T3 Pillar 8B\",\"farePerPassenger\":580.00}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pickupPillar").value("T3 Pillar 8B"))
                .andExpect(jsonPath("$.farePerPassenger").value(580.0));

        // Passenger cannot call driver update or status endpoints
        mockMvc.perform(put("/api/driver/rides/500")
                        .header("Authorization", "Bearer " + passengerJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"pickupPillar\":\"T3 Pillar 8B\"}"))
                .andExpect(status().isForbidden());

        // Transition SCHEDULED -> IN_PROGRESS -> COMPLETED
        mockMvc.perform(patch("/api/driver/rides/500/status")
                        .header("Authorization", "Bearer " + driverJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"IN_PROGRESS\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"));

        mockMvc.perform(patch("/api/driver/rides/500/status")
                        .header("Authorization", "Bearer " + driverJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"COMPLETED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"));

        // Editing after COMPLETED returns 400 Bad Request
        mockMvc.perform(put("/api/driver/rides/500")
                        .header("Authorization", "Bearer " + driverJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"pickupPillar\":\"T3 Pillar 2\"}"))
                .andExpect(status().isBadRequest());
    }
}
