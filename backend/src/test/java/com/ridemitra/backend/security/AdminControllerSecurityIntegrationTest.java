package com.ridemitra.backend.security;

import com.ridemitra.backend.entity.AdminActivityLog;
import com.ridemitra.backend.entity.DriverProfile;
import com.ridemitra.backend.entity.PassengerProfile;
import com.ridemitra.backend.entity.User;
import com.ridemitra.backend.entity.Vehicle;
import com.ridemitra.backend.entity.enums.AdminActionType;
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
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class AdminControllerSecurityIntegrationTest {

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

    private User adminUser;
    private User blockedAdminUser;
    private User passengerUser;
    private User driverUser;
    private PassengerProfile passengerProfile;
    private DriverProfile driverProfile;
    private Vehicle vehicle;

    private String adminJwt;
    private String blockedAdminJwt;
    private String passengerJwt;
    private String driverJwt;

    @BeforeEach
    void setUp() {
        adminUser = new User(
                "System Admin",
                "admin@test.com",
                "+919870000001",
                "bcrypt_admin_secret_hash",
                UserRole.ADMIN,
                UserStatus.ACTIVE
        );
        ReflectionTestUtils.setField(adminUser, "id", 1L);

        blockedAdminUser = new User(
                "Suspended Admin",
                "blocked.admin@test.com",
                "+919870000002",
                "bcrypt_blocked_hash",
                UserRole.ADMIN,
                UserStatus.BLOCKED
        );
        ReflectionTestUtils.setField(blockedAdminUser, "id", 2L);

        passengerUser = User.createPublicRegistration(
                "Sneha Patel",
                "passenger@test.com",
                "+919870000003",
                "bcrypt_passenger_hash",
                UserRole.PASSENGER
        );
        ReflectionTestUtils.setField(passengerUser, "id", 3L);
        passengerProfile = new PassengerProfile(passengerUser);
        passengerProfile.setPreferredAirportCode("BOM");
        ReflectionTestUtils.setField(passengerProfile, "id", 30L);

        driverUser = new User(
                "Rajesh Kumar",
                "driver@test.com",
                "+919870000004",
                "bcrypt_driver_hash",
                UserRole.DRIVER,
                UserStatus.PENDING
        );
        ReflectionTestUtils.setField(driverUser, "id", 4L);
        driverProfile = new DriverProfile(driverUser, "MH1220210004321", LocalDate.now().plusYears(4));
        driverProfile.setPanNumber("ABCDE1234F");
        ReflectionTestUtils.setField(driverProfile, "id", 40L);

        vehicle = new Vehicle(
                driverProfile,
                "MH12AB4321",
                "Maruti Suzuki",
                "Ertiga",
                2023,
                VehicleCategory.SUV,
                6,
                4,
                "RC44556677",
                "INS-5555",
                LocalDate.now().plusMonths(8),
                LocalDate.now().plusMonths(4)
        );
        ReflectionTestUtils.setField(vehicle, "id", 400L);

        when(userRepository.findByEmail("admin@test.com")).thenReturn(Optional.of(adminUser));
        when(userRepository.findByEmail("blocked.admin@test.com")).thenReturn(Optional.of(blockedAdminUser));
        when(userRepository.findByEmail("passenger@test.com")).thenReturn(Optional.of(passengerUser));
        when(userRepository.findByEmail("driver@test.com")).thenReturn(Optional.of(driverUser));

        adminJwt = jwtService.generateAccessToken(adminUser);
        blockedAdminJwt = jwtService.generateAccessToken(blockedAdminUser);
        passengerJwt = jwtService.generateAccessToken(passengerUser);
        driverJwt = jwtService.generateAccessToken(driverUser);
    }

    @Test
    void unauthenticatedRequestsToAdminEndpointsReturnUnauthorized() throws Exception {
        mockMvc.perform(get("/api/admin/me")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/dashboard/stats")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/drivers")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/admin/driver-verifications/40/approve")).andExpect(status().isUnauthorized());
        mockMvc.perform(patch("/api/admin/users/3/block")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Suspicious account behavior\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void passengerAndDriverRolesAreForbiddenOnAdminEndpoints() throws Exception {
        mockMvc.perform(get("/api/admin/dashboard/stats")
                        .header("Authorization", "Bearer " + passengerJwt))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/admin/drivers")
                        .header("Authorization", "Bearer " + driverJwt))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/admin/driver-verifications/40/approve")
                        .header("Authorization", "Bearer " + driverJwt))
                .andExpect(status().isForbidden());
    }

    @Test
    void blockedAdminAccountIsRejectedEvenWithValidJwt() throws Exception {
        mockMvc.perform(get("/api/admin/me")
                        .header("Authorization", "Bearer " + blockedAdminJwt))
                .andExpect(status().isForbidden());
    }

    @Test
    void preservesExistingProtectedTestDashboardAndServesNewStatsEndpoint() throws Exception {
        mockMvc.perform(get("/api/admin/dashboard")
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.access").value("GRANTED_ADMIN"));

        when(userRepository.count()).thenReturn(4L);
        when(userRepository.countByRole(UserRole.PASSENGER)).thenReturn(1L);
        when(userRepository.countByRole(UserRole.DRIVER)).thenReturn(1L);
        when(userRepository.countByRole(UserRole.ADMIN)).thenReturn(2L);
        when(userRepository.countByStatus(UserStatus.ACTIVE)).thenReturn(2L);
        when(userRepository.countByStatus(UserStatus.PENDING)).thenReturn(1L);
        when(userRepository.countByStatus(UserStatus.INACTIVE)).thenReturn(0L);
        when(userRepository.countByStatus(UserStatus.BLOCKED)).thenReturn(1L);
        when(driverProfileRepository.countByVerificationStatus(DriverVerificationStatus.PENDING_REVIEW)).thenReturn(1L);

        mockMvc.perform(get("/api/admin/dashboard/stats")
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalUsers").value(4))
                .andExpect(jsonPath("$.pendingVerificationDrivers").value(1))
                .andExpect(jsonPath("$.bookingsSupported").value(false))
                .andExpect(jsonPath("$.paymentsSupported").value(false));
    }

    @Test
    void adminMeAndSummariesNeverExposeSensitiveFields() throws Exception {
        mockMvc.perform(get("/api/admin/me")
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("admin@test.com"))
                .andExpect(jsonPath("$.role").value("ADMIN"))
                .andExpect(content().string(not(containsString("passwordHash"))))
                .andExpect(content().string(not(containsString("bcrypt_admin_secret_hash"))));

        when(driverProfileRepository.findByUserIdWithUser(4L)).thenReturn(Optional.of(driverProfile));
        when(vehicleRepository.findByDriverProfileId(40L)).thenReturn(Optional.of(vehicle));

        mockMvc.perform(get("/api/admin/drivers/4")
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.panNumberMasked").value("XXXXXX234F"))
                .andExpect(jsonPath("$.vehicle.registrationNumber").value("MH12AB4321"))
                .andExpect(content().string(not(containsString("ABCDE1234F"))))
                .andExpect(content().string(not(containsString("bcrypt_driver_hash"))));
    }

    @Test
    void approvesAndRejectsDriverApplicationsWithValidationAndAuditLogging() throws Exception {
        when(driverProfileRepository.findByIdWithUser(40L)).thenReturn(Optional.of(driverProfile));
        when(vehicleRepository.findByDriverProfileId(40L)).thenReturn(Optional.of(vehicle));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        when(driverProfileRepository.save(any(DriverProfile.class))).thenAnswer(inv -> inv.getArgument(0));

        mockMvc.perform(post("/api/admin/driver-verifications/40/approve")
                        .header("Authorization", "Bearer " + adminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"remarks\":\"Verified documents at airport hub\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accountStatus").value("ACTIVE"))
                .andExpect(jsonPath("$.verification.verificationStatus").value("APPROVED"))
                .andExpect(jsonPath("$.verification.canAcceptRides").value(true));

        verify(adminActivityLogRepository).save(any(AdminActivityLog.class));

        mockMvc.perform(post("/api/admin/driver-verifications/40/reject")
                        .header("Authorization", "Bearer " + adminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"short\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.reason").exists());

        mockMvc.perform(post("/api/admin/driver-verifications/40/reject")
                        .header("Authorization", "Bearer " + adminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Uploaded insurance document date mismatch detected.\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verification.verificationStatus").value("REJECTED"));
    }

    @Test
    void blocksUserRevokesTokensGuardsSelfBlockAndServesHonestBookingPaymentSummaries() throws Exception {
        when(userRepository.findById(3L)).thenReturn(Optional.of(passengerUser));
        when(userRepository.findById(1L)).thenReturn(Optional.of(adminUser));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        mockMvc.perform(patch("/api/admin/users/3/block")
                        .header("Authorization", "Bearer " + adminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Fraudulent cancellation pattern detected.\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("BLOCKED"));

        verify(refreshTokenRepository).revokeAllByUser(passengerUser);

        mockMvc.perform(patch("/api/admin/users/1/block")
                        .header("Authorization", "Bearer " + adminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Attempting invalid self-block operation.\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("cannot block their own account")));

        mockMvc.perform(get("/api/admin/bookings/summary")
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.module").value("BOOKINGS"))
                .andExpect(jsonPath("$.supportedInCurrentPhase").value(false));

        mockMvc.perform(get("/api/admin/payments/summary")
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.module").value("PAYMENTS"))
                .andExpect(jsonPath("$.supportedInCurrentPhase").value(false));

        when(adminActivityLogRepository.findAllFiltered(any(), any(), any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(
                        new AdminActivityLog(
                                adminUser,
                                AdminActionType.USER_BLOCKED,
                                "USER",
                                3L,
                                3L,
                                "ACTIVE",
                                "BLOCKED",
                                "Fraudulent cancellation pattern detected."
                        )
                )));

        mockMvc.perform(get("/api/admin/activities")
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].action").value("USER_BLOCKED"))
                .andExpect(jsonPath("$.content[0].adminEmail").value("admin@test.com"));

        mockMvc.perform(get("/api/admin/users")
                        .param("size", "200")
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isBadRequest());

        when(passengerProfileRepository.findAllFiltered(any(), any(), anyBoolean(), any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(passengerProfile)));

        mockMvc.perform(get("/api/admin/passengers")
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].preferredAirportCode").value("BOM"))
                .andExpect(content().string(not(containsString("bcrypt_passenger_hash"))));
    }
}
