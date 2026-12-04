package com.ridemitra.backend.security;

import com.ridemitra.backend.entity.DriverProfile;
import com.ridemitra.backend.entity.User;
import com.ridemitra.backend.entity.Vehicle;
import com.ridemitra.backend.entity.enums.DriverVerificationStatus;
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

import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.any;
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
class DriverControllerSecurityIntegrationTest {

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
    private DriverProfile driverProfile;
    private String driverJwt;
    private String passengerJwt;
    private String adminJwt;

    @BeforeEach
    void setUp() {
        driverUser = new User(
                "Rajesh Kumar",
                "driver@test.com",
                "+919870000010",
                "bcrypt_driver_secret",
                UserRole.DRIVER,
                UserStatus.PENDING
        );
        ReflectionTestUtils.setField(driverUser, "id", 2L);

        driverProfile = new DriverProfile(driverUser, "KA01-20200012345", LocalDate.now().plusYears(3));
        ReflectionTestUtils.setField(driverProfile, "id", 20L);
        driverProfile.setPanNumber("ABCDE1234F");

        User passengerUser = new User(
                "Sneha Patel", "passenger@test.com", "+919870000001", "p", UserRole.PASSENGER, UserStatus.ACTIVE
        );
        ReflectionTestUtils.setField(passengerUser, "id", 1L);

        User adminUser = new User(
                "Admin User", "admin@test.com", "+919870000003", "a", UserRole.ADMIN, UserStatus.ACTIVE
        );
        ReflectionTestUtils.setField(adminUser, "id", 3L);

        when(userRepository.findByEmail("driver@test.com")).thenReturn(Optional.of(driverUser));
        when(userRepository.findByEmail("passenger@test.com")).thenReturn(Optional.of(passengerUser));
        when(userRepository.findByEmail("admin@test.com")).thenReturn(Optional.of(adminUser));
        when(driverProfileRepository.findByUserId(2L)).thenReturn(Optional.of(driverProfile));

        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        when(driverProfileRepository.save(any(DriverProfile.class))).thenAnswer(inv -> inv.getArgument(0));
        when(vehicleRepository.save(any(Vehicle.class))).thenAnswer(inv -> {
            Vehicle saved = inv.getArgument(0);
            if (saved.getId() == null) {
                ReflectionTestUtils.setField(saved, "id", 200L);
            }
            return saved;
        });

        driverJwt = jwtService.generateAccessToken(driverUser);
        passengerJwt = jwtService.generateAccessToken(passengerUser);
        adminJwt = jwtService.generateAccessToken(adminUser);
    }

    @Test
    void unauthenticatedAndInvalidJwtRequestsReturn401() throws Exception {
        mockMvc.perform(get("/api/driver/profile"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));

        mockMvc.perform(get("/api/driver/vehicle"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/driver/license"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/driver/verification")
                        .header("Authorization", "Bearer invalid.jwt.token"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void passengerAndAdminRolesAreForbiddenFromAllDriverEndpoints() throws Exception {
        mockMvc.perform(get("/api/driver/profile").header("Authorization", "Bearer " + passengerJwt))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        mockMvc.perform(post("/api/driver/vehicle")
                        .header("Authorization", "Bearer " + passengerJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/driver/license").header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/driver/verification").header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isForbidden());
    }

    @Test
    void driverProfileGetAndPutProtectSensitiveFieldsAndRejectInvalidData() throws Exception {
        when(vehicleRepository.findByDriverProfileId(20L)).thenReturn(Optional.empty());

        mockMvc.perform(get("/api/driver/profile")
                        .header("Authorization", "Bearer " + driverJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(2))
                .andExpect(jsonPath("$.driverProfileId").value(20))
                .andExpect(jsonPath("$.email").value("driver@test.com"))
                .andExpect(jsonPath("$.panNumberMasked").value("XXXXXX234F"))
                .andExpect(jsonPath("$.verificationStatus").value("PENDING_REVIEW"))
                .andExpect(jsonPath("$.eligibleForBookings").value(false))
                .andExpect(content().string(not(containsString("bcrypt_driver_secret"))))
                .andExpect(content().string(not(containsString("ABCDE1234F"))));

        String tamperedUpdateJson = """
                {
                    "userId": 999,
                    "fullName": "Rajesh K. Updated",
                    "phoneNumber": "+919870000099",
                    "dateOfBirth": "1989-04-12",
                    "residentialAddress": "42 Airport Road, Bengaluru",
                    "emergencyContactName": "Sunita Kumar",
                    "emergencyContactPhone": "+919845011223",
                    "email": "hack@evil.com",
                    "password": "hacked",
                    "role": "ADMIN",
                    "accountStatus": "ACTIVE",
                    "status": "ACTIVE",
                    "verificationStatus": "APPROVED"
                }
                """;

        when(userRepository.existsByPhoneNumber("+919870000099")).thenReturn(false);

        mockMvc.perform(put("/api/driver/profile")
                        .header("Authorization", "Bearer " + driverJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(tamperedUpdateJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(2))
                .andExpect(jsonPath("$.fullName").value("Rajesh K. Updated"))
                .andExpect(jsonPath("$.email").value("driver@test.com"))
                .andExpect(jsonPath("$.role").value("DRIVER"))
                .andExpect(jsonPath("$.accountStatus").value("PENDING"))
                .andExpect(jsonPath("$.verificationStatus").value("PENDING_REVIEW"));

        assertEquals("driver@test.com", driverUser.getEmail());
        assertEquals(UserRole.DRIVER, driverUser.getRole());
        assertEquals(UserStatus.PENDING, driverUser.getStatus());
        assertEquals(DriverVerificationStatus.PENDING_REVIEW, driverProfile.getVerificationStatus());

        mockMvc.perform(put("/api/driver/profile")
                        .header("Authorization", "Bearer " + driverJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"panNumber\":\"INVALID\",\"phoneNumber\":\"123\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.fieldErrors.panNumber").exists())
                .andExpect(jsonPath("$.fieldErrors.phoneNumber").exists());
    }

    @Test
    void vehicleAndLicenseEndpointsEnforceValidationAndVerificationReset() throws Exception {
        when(vehicleRepository.findByDriverProfileId(20L)).thenReturn(Optional.empty());

        mockMvc.perform(get("/api/driver/vehicle")
                        .header("Authorization", "Bearer " + driverJwt))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));

        String vehicleJson = """
                {
                    "registrationNumber": "KA 01 MJ 4829",
                    "manufacturer": "Toyota",
                    "model": "Etios",
                    "manufacturingYear": 2022,
                    "vehicleCategory": "SEDAN",
                    "passengerCapacityExclDriver": 4,
                    "luggageCapacityBags": 3,
                    "rcNumber": "KA01MJ4829",
                    "insurancePolicyNumber": "POL-8821",
                    "insuranceExpiryDate": "%s",
                    "pucExpiryDate": "%s"
                }
                """.formatted(LocalDate.now().plusYears(1), LocalDate.now().plusMonths(6));

        when(vehicleRepository.existsByDriverProfileId(20L)).thenReturn(false);
        when(vehicleRepository.existsByRegistrationNumber("KA01MJ4829")).thenReturn(false);

        mockMvc.perform(post("/api/driver/vehicle")
                        .header("Authorization", "Bearer " + driverJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(vehicleJson))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.registrationNumber").value("KA01MJ4829"))
                .andExpect(jsonPath("$.allowedRideMitraCapacity").value(3));

        driverProfile.approve("Admin approved", Instant.now());
        String licenseUpdateJson = """
                {
                    "licenseNumber": "KA01-20250099999",
                    "licenseCategory": "Commercial / LMV Transport",
                    "licenseIssueDate": "2024-01-10",
                    "licenseExpiryDate": "%s",
                    "licenseFrontDocumentUrl": "https://cdn.ridemitra.in/dl_front.jpg",
                    "licenseBackDocumentUrl": "https://cdn.ridemitra.in/dl_back.jpg"
                }
                """.formatted(LocalDate.now().plusYears(5));

        when(driverProfileRepository.existsByLicenseNumber("KA01-20250099999")).thenReturn(false);

        mockMvc.perform(put("/api/driver/license")
                        .header("Authorization", "Bearer " + driverJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(licenseUpdateJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.licenseNumber").value("KA01-20250099999"))
                .andExpect(jsonPath("$.verificationStatus").value("PENDING_REVIEW"));

        assertFalse(driverProfile.isAvailable());
    }

    @Test
    void verificationAndAvailabilityEndpointsBlockUnverifiedDriversAndAllowVerifiedDrivers() throws Exception {
        when(vehicleRepository.findByDriverProfileId(20L)).thenReturn(Optional.empty());

        mockMvc.perform(get("/api/driver/verification")
                        .header("Authorization", "Bearer " + driverJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verificationStatus").value("PENDING_REVIEW"))
                .andExpect(jsonPath("$.canAcceptRides").value(false));

        mockMvc.perform(get("/api/driver/verification/eligibility")
                        .header("Authorization", "Bearer " + driverJwt))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        mockMvc.perform(patch("/api/driver/availability")
                        .header("Authorization", "Bearer " + driverJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"available\":true}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        driverUser.setStatus(UserStatus.ACTIVE);
        driverProfile.approve("Admin compliance verified", Instant.now());
        Vehicle validVehicle = new Vehicle(
                driverProfile, "KA01MJ4829", "Toyota", "Etios", 2022, VehicleCategory.SEDAN,
                4, 3, "KA01MJ4829", "POL-1", LocalDate.now().plusYears(1), LocalDate.now().plusMonths(6)
        );
        when(vehicleRepository.findByDriverProfileId(20L)).thenReturn(Optional.of(validVehicle));

        mockMvc.perform(get("/api/driver/verification/eligibility")
                        .header("Authorization", "Bearer " + driverJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.canAcceptRides").value(true));

        mockMvc.perform(patch("/api/driver/availability")
                        .header("Authorization", "Bearer " + driverJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"available\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.available").value(true))
                .andExpect(jsonPath("$.eligibleForBookings").value(true));
    }
}
