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
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class RideMatchingControllerSecurityIntegrationTest {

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
    private Ride sampleRide;
    private Instant preferredTime;

    private String passengerJwt;
    private String driverJwt;
    private String adminJwt;

    @BeforeEach
    void setUp() {
        passengerUser = new User("Sneha Patel", "passenger@test.com", "+919870000010", "bcrypt_passenger_secret", UserRole.PASSENGER, UserStatus.ACTIVE);
        ReflectionTestUtils.setField(passengerUser, "id", 1L);

        driverUser = new User("Suresh Kumar", "driver@test.com", "+919870000011", "bcrypt_driver_secret", UserRole.DRIVER, UserStatus.ACTIVE);
        ReflectionTestUtils.setField(driverUser, "id", 2L);

        adminUser = new User("Admin", "admin@test.com", "+919870000012", "bcrypt_admin_secret", UserRole.ADMIN, UserStatus.ACTIVE);
        ReflectionTestUtils.setField(adminUser, "id", 3L);

        DriverProfile driverProfile = new DriverProfile(driverUser, "DL0120210001234", LocalDate.now().plusYears(3));
        driverProfile.setPanNumber("ABCDE1234F");
        driverProfile.approve("Verified", Instant.now());
        driverProfile.setAverageRating(new BigDecimal("4.85"));
        ReflectionTestUtils.setField(driverProfile, "id", 20L);

        Vehicle vehicle = new Vehicle(
                driverProfile, "DL01AB1234", "Maruti Suzuki", "Dzire", 2023, VehicleCategory.SEDAN,
                4, 3, "RC112233", "INS-2026", LocalDate.now().plusMonths(6), LocalDate.now().plusMonths(6)
        );
        ReflectionTestUtils.setField(vehicle, "id", 200L);

        preferredTime = Instant.now().plus(2, ChronoUnit.HOURS);
        sampleRide = new Ride(
                driverProfile, vehicle, "DEL", "IGI Airport", "Terminal 3", "T3 Pillar 14B",
                "DLF Cyber City", "Gurugram", preferredTime, 3, 2, new BigDecimal("540.00"), null
        );
        sampleRide.setDestinationLatitude(28.4950);
        sampleRide.setDestinationLongitude(77.0895);
        ReflectionTestUtils.setField(sampleRide, "id", 500L);

        when(userRepository.findByEmail("passenger@test.com")).thenReturn(Optional.of(passengerUser));
        when(userRepository.findByEmail("driver@test.com")).thenReturn(Optional.of(driverUser));
        when(userRepository.findByEmail("admin@test.com")).thenReturn(Optional.of(adminUser));

        passengerJwt = jwtService.generateAccessToken(passengerUser);
        driverJwt = jwtService.generateAccessToken(driverUser);
        adminJwt = jwtService.generateAccessToken(adminUser);
    }

    @Test
    void enforcesAuthenticationAndPassengerOnlyAuthorization() throws Exception {
        String payload = String.format("""
                {
                    "sourceAirportCode": "DEL",
                    "destinationName": "DLF Cyber City",
                    "preferredDepartureTime": "%s",
                    "requestedSeats": 1,
                    "requiredLuggageBags": 1
                }
                """, preferredTime);

        mockMvc.perform(post("/api/passenger/matches")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/passenger/matches")
                        .header("Authorization", "Bearer " + driverJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/passenger/matches")
                        .header("Authorization", "Bearer " + adminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/passenger/matches/quick")
                        .param("airportCode", "DEL")
                        .param("destination", "DLF Cyber City")
                        .param("preferredDepartureTime", preferredTime.toString())
                        .header("Authorization", "Bearer " + driverJwt))
                .andExpect(status().isForbidden());
    }

    @Test
    void matchesRidesViaPostAndQuickEndpointsWithoutLeakingSensitiveData() throws Exception {
        when(rideRepository.findMatchCandidates(
                eq(RideStatus.SCHEDULED), eq("DEL"), anyInt(), anyInt(),
                any(Instant.class), any(Instant.class),
                eq(UserStatus.ACTIVE), eq(DriverVerificationStatus.APPROVED), any(LocalDate.class)
        )).thenReturn(List.of(sampleRide));

        String payload = String.format("""
                {
                    "sourceAirportCode": "DEL",
                    "preferredTerminal": "Terminal 3",
                    "preferredPillar": "T3 Pillar 14B",
                    "pickupLatitude": 28.5562,
                    "pickupLongitude": 77.1000,
                    "destinationName": "DLF Cyber City",
                    "destinationLocality": "Gurugram",
                    "destinationLatitude": 28.4950,
                    "destinationLongitude": 77.0895,
                    "preferredDepartureTime": "%s",
                    "requestedSeats": 1,
                    "requiredLuggageBags": 1,
                    "rideOptionType": "SHARED_POOL",
                    "preferredVehicleCategory": "SEDAN"
                }
                """, preferredTime);

        mockMvc.perform(post("/api/passenger/matches")
                        .header("Authorization", "Bearer " + passengerJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.exactMatchCount").value(1))
                .andExpect(jsonPath("$.matches[0].ride.rideId").value(500))
                .andExpect(jsonPath("$.matches[0].rideVersion").value(0))
                .andExpect(jsonPath("$.matches[0].matchQuality").value("EXACT"))
                .andExpect(jsonPath("$.matches[0].destinationDistanceKm").value(0.0))
                .andExpect(content().string(not(containsString("bcrypt_driver_secret"))))
                .andExpect(content().string(not(containsString("ABCDE1234F"))));

        mockMvc.perform(get("/api/passenger/matches/quick")
                        .param("airportCode", "DEL")
                        .param("destination", "DLF Cyber City")
                        .param("preferredDepartureTime", preferredTime.toString())
                        .header("Authorization", "Bearer " + passengerJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.exactMatchCount").value(1))
                .andExpect(jsonPath("$.matches[0].ride.rideId").value(500));
    }

    @Test
    void returnsBadRequestForIncompleteCoordinatePairsAndInvalidParams() throws Exception {
        String invalidCoordPayload = String.format("""
                {
                    "sourceAirportCode": "DEL",
                    "destinationName": "DLF Cyber City",
                    "destinationLatitude": 28.4950,
                    "preferredDepartureTime": "%s",
                    "requestedSeats": 1,
                    "requiredLuggageBags": 1
                }
                """, preferredTime);

        mockMvc.perform(post("/api/passenger/matches")
                        .header("Authorization", "Bearer " + passengerJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidCoordPayload))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("Destination latitude and destination longitude")));
    }
}
