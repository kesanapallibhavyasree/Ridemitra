package com.ridemitra.backend.security;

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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Optional;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class RoleBasedAuthorizationTest {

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

    private String passengerJwt;
    private String driverJwt;
    private String adminJwt;

    @BeforeEach
    void setUp() {
        User passenger = new User("Passenger User", "passenger@test.com", "+919870000001", "p", UserRole.PASSENGER, UserStatus.ACTIVE);
        User driver = new User("Driver User", "driver@test.com", "+919870000002", "d", UserRole.DRIVER, UserStatus.ACTIVE);
        User admin = new User("Admin User", "admin@test.com", "+919870000003", "a", UserRole.ADMIN, UserStatus.ACTIVE);

        when(userRepository.findByEmail("passenger@test.com")).thenReturn(Optional.of(passenger));
        when(userRepository.findByEmail("driver@test.com")).thenReturn(Optional.of(driver));
        when(userRepository.findByEmail("admin@test.com")).thenReturn(Optional.of(admin));

        passengerJwt = jwtService.generateAccessToken(passenger);
        driverJwt = jwtService.generateAccessToken(driver);
        adminJwt = jwtService.generateAccessToken(admin);
    }

    @Test
    void unauthenticatedRequestIsRejectedWith401() throws Exception {
        mockMvc.perform(get("/api/passenger/dashboard"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.error").value("Unauthorized"));
    }

    @Test
    void passengerCanAccessPassengerEndpointButNotDriverOrAdmin() throws Exception {
        mockMvc.perform(get("/api/passenger/dashboard")
                        .header("Authorization", "Bearer " + passengerJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.access").value("GRANTED_PASSENGER"));

        mockMvc.perform(get("/api/driver/dashboard")
                        .header("Authorization", "Bearer " + passengerJwt))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.error").value("Forbidden"));

        mockMvc.perform(get("/api/admin/dashboard")
                        .header("Authorization", "Bearer " + passengerJwt))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.error").value("Forbidden"));
    }

    @Test
    void driverCanAccessDriverEndpointButNotPassengerOrAdmin() throws Exception {
        mockMvc.perform(get("/api/driver/dashboard")
                        .header("Authorization", "Bearer " + driverJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.access").value("GRANTED_DRIVER"));

        mockMvc.perform(get("/api/passenger/dashboard")
                        .header("Authorization", "Bearer " + driverJwt))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.error").value("Forbidden"));

        mockMvc.perform(get("/api/admin/dashboard")
                        .header("Authorization", "Bearer " + driverJwt))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.error").value("Forbidden"));
    }

    @Test
    void adminCanAccessAdminEndpointButNotPassengerOrDriver() throws Exception {
        mockMvc.perform(get("/api/admin/dashboard")
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.access").value("GRANTED_ADMIN"));

        mockMvc.perform(get("/api/passenger/dashboard")
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.error").value("Forbidden"));

        mockMvc.perform(get("/api/driver/dashboard")
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.error").value("Forbidden"));
    }
}
