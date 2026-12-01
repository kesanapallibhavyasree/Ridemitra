package com.ridemitra.backend.controller;

import com.ridemitra.backend.dto.PassengerProfileResponse;
import com.ridemitra.backend.dto.UpdatePassengerProfileRequest;
import com.ridemitra.backend.entity.User;
import com.ridemitra.backend.entity.enums.UserRole;
import com.ridemitra.backend.entity.enums.UserStatus;
import com.ridemitra.backend.exception.ResourceNotFoundException;
import com.ridemitra.backend.security.CustomUserDetailsService;
import com.ridemitra.backend.security.JwtAccessDeniedHandler;
import com.ridemitra.backend.security.JwtAuthenticationEntryPoint;
import com.ridemitra.backend.security.SecurityUserDetails;
import com.ridemitra.backend.service.JwtService;
import com.ridemitra.backend.service.PassengerProfileService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = PassengerProfileController.class)
@AutoConfigureMockMvc(addFilters = false)
class PassengerProfileControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private PassengerProfileService passengerProfileService;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private CustomUserDetailsService customUserDetailsService;

    @MockitoBean
    private JwtAuthenticationEntryPoint jwtAuthenticationEntryPoint;

    @MockitoBean
    private JwtAccessDeniedHandler jwtAccessDeniedHandler;

    @Test
    void getProfileReturnsOkForAuthenticatedPassenger() throws Exception {
        Authentication auth = passengerAuthentication("sneha@example.com");
        PassengerProfileResponse response = sampleResponse("Sneha Patel", "DEL");

        when(passengerProfileService.getCurrentPassengerProfile("sneha@example.com")).thenReturn(response);

        mockMvc.perform(get("/api/passenger/profile").principal(auth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(1))
                .andExpect(jsonPath("$.email").value("sneha@example.com"))
                .andExpect(jsonPath("$.fullName").value("Sneha Patel"))
                .andExpect(jsonPath("$.preferredAirportCode").value("DEL"))
                .andExpect(jsonPath("$.role").value("PASSENGER"));
    }

    @Test
    void getProfileReturnsNotFoundWhenProfileIsMissing() throws Exception {
        Authentication auth = passengerAuthentication("sneha@example.com");

        when(passengerProfileService.getCurrentPassengerProfile("sneha@example.com"))
                .thenThrow(new ResourceNotFoundException("Passenger profile not found for the authenticated user."));

        mockMvc.perform(get("/api/passenger/profile").principal(auth))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").value("Not Found"))
                .andExpect(jsonPath("$.message").value("Passenger profile not found for the authenticated user."));
    }

    @Test
    void getProfileReturnsUnauthorizedWhenAuthenticationPrincipalIsMissing() throws Exception {
        mockMvc.perform(get("/api/passenger/profile"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void updateProfileUsesAuthenticatedPrincipalAndIgnoresDisallowedRequestFields() throws Exception {
        Authentication auth = passengerAuthentication("sneha@example.com");
        PassengerProfileResponse response = sampleResponse("Sneha Updated", "BLR");

        when(passengerProfileService.updateCurrentPassengerProfile(eq("sneha@example.com"), any()))
                .thenReturn(response);

        String payload = """
                {
                    "userId": 999,
                    "fullName": "Sneha Updated",
                    "phoneNumber": "+919876543219",
                    "preferredAirportCode": "BLR",
                    "emergencyContactName": "Rajesh Patel",
                    "emergencyContactPhone": "+919811122233",
                    "email": "tampered@evil.com",
                    "password": "HackedPassword",
                    "role": "ADMIN",
                    "status": "BLOCKED",
                    "identityVerified": true
                }
                """;

        mockMvc.perform(put("/api/passenger/profile")
                        .principal(auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(1))
                .andExpect(jsonPath("$.email").value("sneha@example.com"))
                .andExpect(jsonPath("$.role").value("PASSENGER"))
                .andExpect(jsonPath("$.fullName").value("Sneha Updated"))
                .andExpect(jsonPath("$.preferredAirportCode").value("BLR"));

        ArgumentCaptor<UpdatePassengerProfileRequest> captor =
                ArgumentCaptor.forClass(UpdatePassengerProfileRequest.class);
        verify(passengerProfileService).updateCurrentPassengerProfile(eq("sneha@example.com"), captor.capture());
        assertEquals("Sneha Updated", captor.getValue().fullName());
        assertEquals("+919876543219", captor.getValue().phoneNumber());
        assertEquals("BLR", captor.getValue().preferredAirportCode());
    }

    @Test
    void updateProfileReturnsBadRequestOnValidationFailure() throws Exception {
        Authentication auth = passengerAuthentication("sneha@example.com");

        String invalidPayload = """
                {
                    "fullName": " ",
                    "phoneNumber": "invalid-phone",
                    "preferredAirportCode": "INVALID_CODE_TOO_LONG",
                    "emergencyContactPhone": "123"
                }
                """;

        mockMvc.perform(put("/api/passenger/profile")
                        .principal(auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidPayload))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Bad Request"))
                .andExpect(jsonPath("$.message").value("Request validation failed."))
                .andExpect(jsonPath("$.fieldErrors.fullName").exists())
                .andExpect(jsonPath("$.fieldErrors.phoneNumber").exists())
                .andExpect(jsonPath("$.fieldErrors.preferredAirportCode").exists())
                .andExpect(jsonPath("$.fieldErrors.emergencyContactPhone").exists());
    }

    private Authentication passengerAuthentication(String email) {
        User user = new User("Sneha Patel", email, "+919876543210", "hashed", UserRole.PASSENGER, UserStatus.ACTIVE);
        ReflectionTestUtils.setField(user, "id", 1L);
        SecurityUserDetails principal = new SecurityUserDetails(user);
        return new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());
    }

    private PassengerProfileResponse sampleResponse(String fullName, String airportCode) {
        return new PassengerProfileResponse(
                1L,
                10L,
                fullName,
                "sneha@example.com",
                "+919876543210",
                UserRole.PASSENGER,
                UserStatus.ACTIVE,
                airportCode,
                "Rajesh Patel",
                "+919811122233",
                false,
                new BigDecimal("4.90"),
                3,
                Instant.now(),
                Instant.now()
        );
    }
}
