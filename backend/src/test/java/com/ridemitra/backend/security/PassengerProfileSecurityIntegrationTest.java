package com.ridemitra.backend.security;

import com.ridemitra.backend.entity.PassengerProfile;
import com.ridemitra.backend.entity.User;
import com.ridemitra.backend.entity.enums.UserRole;
import com.ridemitra.backend.entity.enums.UserStatus;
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
import java.util.Optional;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class PassengerProfileSecurityIntegrationTest {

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
    private PassengerProfile passengerProfile;
    private String passengerJwt;
    private String driverJwt;
    private String adminJwt;

    @BeforeEach
    void setUp() {
        passengerUser = new User(
                "Sneha Patel",
                "passenger@test.com",
                "+919870000001",
                "bcrypt_secret_hash",
                UserRole.PASSENGER,
                UserStatus.ACTIVE
        );
        ReflectionTestUtils.setField(passengerUser, "id", 1L);

        passengerProfile = new PassengerProfile(passengerUser);
        ReflectionTestUtils.setField(passengerProfile, "id", 10L);
        passengerProfile.setPreferredAirportCode("DEL");
        passengerProfile.setEmergencyContactName("Rajesh Patel");
        passengerProfile.setEmergencyContactPhone("+919811122233");
        passengerProfile.setAverageRating(new BigDecimal("4.85"));
        passengerProfile.setCompletedRidesCount(5);

        User driverUser = new User("Driver User", "driver@test.com", "+919870000002", "d", UserRole.DRIVER, UserStatus.ACTIVE);
        ReflectionTestUtils.setField(driverUser, "id", 2L);

        User adminUser = new User("Admin User", "admin@test.com", "+919870000003", "a", UserRole.ADMIN, UserStatus.ACTIVE);
        ReflectionTestUtils.setField(adminUser, "id", 3L);

        when(userRepository.findByEmail("passenger@test.com")).thenReturn(Optional.of(passengerUser));
        when(userRepository.findByEmail("driver@test.com")).thenReturn(Optional.of(driverUser));
        when(userRepository.findByEmail("admin@test.com")).thenReturn(Optional.of(adminUser));

        when(passengerProfileRepository.findByUserId(1L)).thenReturn(Optional.of(passengerProfile));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        when(passengerProfileRepository.save(any(PassengerProfile.class))).thenAnswer(inv -> inv.getArgument(0));

        passengerJwt = jwtService.generateAccessToken(passengerUser);
        driverJwt = jwtService.generateAccessToken(driverUser);
        adminJwt = jwtService.generateAccessToken(adminUser);
    }

    @Test
    void unauthenticatedRequestsAreRejectedWith401() throws Exception {
        mockMvc.perform(get("/api/passenger/profile"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.error").value("Unauthorized"));

        mockMvc.perform(put("/api/passenger/profile")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Hacker\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.error").value("Unauthorized"));
    }

    @Test
    void invalidJwtTokenIsRejectedWith401() throws Exception {
        mockMvc.perform(get("/api/passenger/profile")
                        .header("Authorization", "Bearer invalid.jwt.token"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void driverAndAdminAreForbiddenFromPassengerProfileEndpoints() throws Exception {
        String validUpdateJson = "{\"fullName\":\"Updated Name\"}";

        mockMvc.perform(get("/api/passenger/profile")
                        .header("Authorization", "Bearer " + driverJwt))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.error").value("Forbidden"));

        mockMvc.perform(put("/api/passenger/profile")
                        .header("Authorization", "Bearer " + driverJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validUpdateJson))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        mockMvc.perform(get("/api/passenger/profile")
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        mockMvc.perform(put("/api/passenger/profile")
                        .header("Authorization", "Bearer " + adminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validUpdateJson))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    void authenticatedPassengerCanGetProfileWithoutSensitiveDataLeakage() throws Exception {
        mockMvc.perform(get("/api/passenger/profile")
                        .header("Authorization", "Bearer " + passengerJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(1))
                .andExpect(jsonPath("$.profileId").value(10))
                .andExpect(jsonPath("$.fullName").value("Sneha Patel"))
                .andExpect(jsonPath("$.email").value("passenger@test.com"))
                .andExpect(jsonPath("$.phoneNumber").value("+919870000001"))
                .andExpect(jsonPath("$.role").value("PASSENGER"))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.preferredAirportCode").value("DEL"))
                .andExpect(jsonPath("$.emergencyContactName").value("Rajesh Patel"))
                .andExpect(jsonPath("$.emergencyContactPhone").value("+919811122233"))
                .andExpect(jsonPath("$.identityVerified").value(false))
                .andExpect(jsonPath("$.completedRidesCount").value(5))
                .andExpect(content().string(not(containsString("bcrypt_secret_hash"))));
    }

    @Test
    void authenticatedPassengerReceives404WhenProfileIsMissing() throws Exception {
        when(passengerProfileRepository.findByUserId(1L)).thenReturn(Optional.empty());

        mockMvc.perform(get("/api/passenger/profile")
                        .header("Authorization", "Bearer " + passengerJwt))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").value("Not Found"))
                .andExpect(jsonPath("$.message").value("Passenger profile not found for the authenticated user."));

        mockMvc.perform(put("/api/passenger/profile")
                        .header("Authorization", "Bearer " + passengerJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Sneha Updated\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").value("Not Found"));
    }

    @Test
    void authenticatedPassengerCanUpdatePermittedFieldsAndCannotTamperWithSecuritySensitiveFields() throws Exception {
        when(userRepository.existsByPhoneNumber("+919870000099")).thenReturn(false);

        String tamperedRequestJson = """
                {
                    "userId": 999,
                    "fullName": "Sneha Sharma",
                    "phoneNumber": "+919870000099",
                    "preferredAirportCode": "blr",
                    "emergencyContactName": "Ananya Sharma",
                    "emergencyContactPhone": "+919845000111",
                    "email": "attacker@evil.com",
                    "password": "EvilPassword@123",
                    "passwordHash": "evil_hash",
                    "role": "ADMIN",
                    "status": "BLOCKED",
                    "identityVerified": true,
                    "averageRating": 5.00,
                    "completedRidesCount": 999
                }
                """;

        mockMvc.perform(put("/api/passenger/profile")
                        .header("Authorization", "Bearer " + passengerJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(tamperedRequestJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(1))
                .andExpect(jsonPath("$.fullName").value("Sneha Sharma"))
                .andExpect(jsonPath("$.phoneNumber").value("+919870000099"))
                .andExpect(jsonPath("$.preferredAirportCode").value("BLR"))
                .andExpect(jsonPath("$.emergencyContactName").value("Ananya Sharma"))
                .andExpect(jsonPath("$.emergencyContactPhone").value("+919845000111"))
                .andExpect(jsonPath("$.email").value("passenger@test.com"))
                .andExpect(jsonPath("$.role").value("PASSENGER"))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.identityVerified").value(false))
                .andExpect(jsonPath("$.completedRidesCount").value(5));

        assertEquals("passenger@test.com", passengerUser.getEmail());
        assertEquals("bcrypt_secret_hash", passengerUser.getPasswordHash());
        assertEquals(UserRole.PASSENGER, passengerUser.getRole());
        assertEquals(UserStatus.ACTIVE, passengerUser.getStatus());
        assertFalse(passengerProfile.isIdentityVerified());
        assertEquals(5, passengerProfile.getCompletedRidesCount());
    }

    @Test
    void updateProfileRejectsInvalidInputAndDuplicatePhoneWith400() throws Exception {
        String invalidInputJson = """
                {
                    "fullName": "",
                    "phoneNumber": "bad",
                    "emergencyContactPhone": "bad-phone"
                }
                """;

        mockMvc.perform(put("/api/passenger/profile")
                        .header("Authorization", "Bearer " + passengerJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidInputJson))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Request validation failed."))
                .andExpect(jsonPath("$.fieldErrors.fullName").exists())
                .andExpect(jsonPath("$.fieldErrors.phoneNumber").exists())
                .andExpect(jsonPath("$.fieldErrors.emergencyContactPhone").exists());

        when(userRepository.existsByPhoneNumber("+919870000002")).thenReturn(true);

        mockMvc.perform(put("/api/passenger/profile")
                        .header("Authorization", "Bearer " + passengerJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phoneNumber\":\"+919870000002\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Phone number is already in use."));
    }
}
