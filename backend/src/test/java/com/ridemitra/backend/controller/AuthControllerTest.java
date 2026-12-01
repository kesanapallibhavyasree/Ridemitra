package com.ridemitra.backend.controller;

import com.ridemitra.backend.dto.AuthResponse;
import com.ridemitra.backend.dto.DriverRegistrationRequest;
import com.ridemitra.backend.dto.LoginRequest;
import com.ridemitra.backend.dto.PassengerRegistrationRequest;
import com.ridemitra.backend.dto.RefreshTokenRequest;
import com.ridemitra.backend.dto.UserSummaryResponse;
import com.ridemitra.backend.entity.enums.UserRole;
import com.ridemitra.backend.entity.enums.UserStatus;
import com.ridemitra.backend.security.CustomUserDetailsService;
import com.ridemitra.backend.security.JwtAccessDeniedHandler;
import com.ridemitra.backend.security.JwtAuthenticationEntryPoint;
import com.ridemitra.backend.service.AuthService;
import com.ridemitra.backend.service.JwtService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {AuthController.class, ProtectedTestController.class})
@AutoConfigureMockMvc(addFilters = false) // Unit test endpoint controller mapping and validation
class AuthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuthService authService;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private CustomUserDetailsService customUserDetailsService;

    @MockitoBean
    private JwtAuthenticationEntryPoint jwtAuthenticationEntryPoint;

    @MockitoBean
    private JwtAccessDeniedHandler jwtAccessDeniedHandler;

    @Test
    void registerPassengerValidatesInputsAndReturnsCreated() throws Exception {
        String json = """
                {
                    "fullName": "Sneha Patel",
                    "email": "sneha@example.com",
                    "phoneNumber": "+919876543210",
                    "password": "Password@123"
                }
                """;

        UserSummaryResponse userSummary = new UserSummaryResponse(
                1L, "Sneha Patel", "sneha@example.com", "+919876543210", UserRole.PASSENGER, UserStatus.ACTIVE
        );
        AuthResponse authResponse = new AuthResponse("access_token", "refresh_token", 900000L, userSummary);

        when(authService.registerPassenger(any())).thenReturn(authResponse);

        mockMvc.perform(post("/api/auth/register/passenger")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.accessToken").value("access_token"))
                .andExpect(jsonPath("$.user.email").value("sneha@example.com"))
                .andExpect(jsonPath("$.user.role").value("PASSENGER"));
    }

    @Test
    void registerDriverValidatesInputsAndReturnsCreated() throws Exception {
        String json = """
                {
                    "fullName": "Vikram Rao",
                    "email": "vikram@example.com",
                    "phoneNumber": "+919876543211",
                    "password": "Password@123",
                    "licenseNumber": "KA01-20220011223",
                    "licenseExpiryDate": "2030-05-15"
                }
                """;

        UserSummaryResponse userSummary = new UserSummaryResponse(
                2L, "Vikram Rao", "vikram@example.com", "+919876543211", UserRole.DRIVER, UserStatus.PENDING
        );
        AuthResponse authResponse = new AuthResponse("access_driver", "refresh_driver", 900000L, userSummary);

        when(authService.registerDriver(any())).thenReturn(authResponse);

        mockMvc.perform(post("/api/auth/register/driver")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.user.role").value("DRIVER"))
                .andExpect(jsonPath("$.user.status").value("PENDING"));
    }

    @Test
    void loginEndpointAuthenticatesAndReturnsOk() throws Exception {
        String json = """
                {
                    "email": "user@example.com",
                    "password": "Password@123"
                }
                """;
        UserSummaryResponse userSummary = new UserSummaryResponse(
                1L, "Test User", "user@example.com", "+919876543210", UserRole.PASSENGER, UserStatus.ACTIVE
        );
        AuthResponse authResponse = new AuthResponse("token123", "ref123", 900000L, userSummary);

        when(authService.login(any())).thenReturn(authResponse);

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").value("token123"));
    }

    @Test
    void logoutEndpointReturnsOkMessage() throws Exception {
        String json = """
                {
                    "refreshToken": "token_to_revoke"
                }
                """;

        mockMvc.perform(post("/api/auth/logout")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Logged out successfully."));
    }
}
