package com.ridemitra.backend.security;

import com.ridemitra.backend.entity.User;
import com.ridemitra.backend.entity.enums.UserRole;
import com.ridemitra.backend.entity.enums.UserStatus;
import com.ridemitra.backend.service.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JwtServiceTest {

    private JwtService jwtService;
    private User testUser;

    @BeforeEach
    void setUp() {
        // 256-bit test secret
        String testSecret = "404E635266556A586E3272357538782F413F4428472B4B6250645367566B5970";
        jwtService = new JwtService(testSecret, 3600000L); // 1 hour

        testUser = new User(
                "John Doe",
                "john.doe@example.com",
                "+919876543210",
                "encodedPassword",
                UserRole.PASSENGER,
                UserStatus.ACTIVE
        );
    }

    @Test
    void generatesAndValidatesAccessToken() {
        String token = jwtService.generateAccessToken(testUser);
        assertNotNull(token);
        assertFalse(token.isBlank());

        assertEquals("john.doe@example.com", jwtService.extractEmail(token));
        assertEquals(UserRole.PASSENGER, jwtService.extractRole(token));
        assertTrue(jwtService.isTokenValid(token, "john.doe@example.com"));
        assertFalse(jwtService.isTokenValid(token, "other@example.com"));
    }

    @Test
    void rejectsExpiredToken() {
        // Expired jwt service (negative duration)
        JwtService expiredJwtService = new JwtService(
                "404E635266556A586E3272357538782F413F4428472B4B6250645367566B5970",
                -1000L
        );
        String expiredToken = expiredJwtService.generateAccessToken(testUser);

        assertFalse(jwtService.isTokenValid(expiredToken, testUser.getEmail()));
    }

    @Test
    void rejectsInvalidSignature() {
        JwtService otherJwtService = new JwtService(
                "804E635266556A586E3272357538782F413F4428472B4B6250645367566B5970",
                3600000L
        );
        String token = otherJwtService.generateAccessToken(testUser);

        assertFalse(jwtService.isTokenValid(token, testUser.getEmail()));
    }
}
