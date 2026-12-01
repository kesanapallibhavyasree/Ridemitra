package com.ridemitra.backend.service;

import com.ridemitra.backend.dto.AuthResponse;
import com.ridemitra.backend.dto.DriverRegistrationRequest;
import com.ridemitra.backend.dto.LoginRequest;
import com.ridemitra.backend.dto.PassengerRegistrationRequest;
import com.ridemitra.backend.dto.RefreshTokenRequest;
import com.ridemitra.backend.entity.DriverProfile;
import com.ridemitra.backend.entity.PassengerProfile;
import com.ridemitra.backend.entity.RefreshToken;
import com.ridemitra.backend.entity.User;
import com.ridemitra.backend.entity.enums.DriverVerificationStatus;
import com.ridemitra.backend.entity.enums.UserRole;
import com.ridemitra.backend.entity.enums.UserStatus;
import com.ridemitra.backend.exception.InvalidRequestException;
import com.ridemitra.backend.repository.DriverProfileRepository;
import com.ridemitra.backend.repository.PassengerProfileRepository;
import com.ridemitra.backend.repository.RefreshTokenRepository;
import com.ridemitra.backend.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private PassengerProfileRepository passengerProfileRepository;

    @Mock
    private DriverProfileRepository driverProfileRepository;

    @Mock
    private RefreshTokenRepository refreshTokenRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private JwtService jwtService;

    private RefreshTokenService refreshTokenService;
    private AuthService authService;

    @BeforeEach
    void setUp() {
        refreshTokenService = new RefreshTokenService(refreshTokenRepository, 604800000L);
        authService = new AuthService(
                userRepository,
                passengerProfileRepository,
                driverProfileRepository,
                passwordEncoder,
                jwtService,
                refreshTokenService
        );
    }

    @Test
    void registerPassengerSuccessfullyHashesPasswordAndSetsActiveStatus() {
        PassengerRegistrationRequest request = new PassengerRegistrationRequest(
                "Anita Desai",
                "anita@example.com",
                "+919876543210",
                "Secret@123"
        );

        when(userRepository.existsByEmail("anita@example.com")).thenReturn(false);
        when(userRepository.existsByPhoneNumber("+919876543210")).thenReturn(false);
        when(passwordEncoder.encode("Secret@123")).thenReturn("bcryptHash123");
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(jwtService.generateAccessToken(any(User.class))).thenReturn("access_token_123");
        when(jwtService.getAccessTokenExpirationMs()).thenReturn(900000L);

        AuthResponse response = authService.registerPassenger(request);

        assertNotNull(response);
        assertEquals("access_token_123", response.accessToken());
        assertEquals("anita@example.com", response.user().email());
        assertEquals(UserRole.PASSENGER, response.user().role());
        assertEquals(UserStatus.ACTIVE, response.user().status());

        verify(passengerProfileRepository).save(any(PassengerProfile.class));
    }

    @Test
    void registerDriverSuccessfullySetsPendingStatusAndUnverified() {
        DriverRegistrationRequest request = new DriverRegistrationRequest(
                "Ramesh Rao",
                "ramesh@example.com",
                "+919876543211",
                "Driver@123",
                "KA01-20220011223",
                LocalDate.now().plusYears(4)
        );

        when(userRepository.existsByEmail("ramesh@example.com")).thenReturn(false);
        when(userRepository.existsByPhoneNumber("+919876543211")).thenReturn(false);
        when(driverProfileRepository.existsByLicenseNumber("KA01-20220011223")).thenReturn(false);
        when(passwordEncoder.encode("Driver@123")).thenReturn("bcryptHashDriver");
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(jwtService.generateAccessToken(any(User.class))).thenReturn("access_token_driver");
        when(jwtService.getAccessTokenExpirationMs()).thenReturn(900000L);

        AuthResponse response = authService.registerDriver(request);

        assertNotNull(response);
        assertEquals(UserRole.DRIVER, response.user().role());
        assertEquals(UserStatus.PENDING, response.user().status());

        verify(driverProfileRepository).save(any(DriverProfile.class));
    }

    @Test
    void registrationRejectsDuplicateEmailOrPhone() {
        PassengerRegistrationRequest request = new PassengerRegistrationRequest(
                "Duplicate Test",
                "existing@example.com",
                "+919876543212",
                "Password123"
        );

        when(userRepository.existsByEmail("existing@example.com")).thenReturn(true);

        InvalidRequestException ex = assertThrows(
                InvalidRequestException.class,
                () -> authService.registerPassenger(request)
        );
        assertEquals("Email address is already in use.", ex.getMessage());
    }

    @Test
    void loginRejectsInvalidPasswordOrUnregisteredEmail() {
        LoginRequest request = new LoginRequest("unknown@example.com", "Password123");
        when(userRepository.findByEmail("unknown@example.com")).thenReturn(Optional.empty());

        assertThrows(InvalidRequestException.class, () -> authService.login(request));

        User user = new User("Test", "user@example.com", "+919876543213", "encoded", UserRole.PASSENGER, UserStatus.ACTIVE);
        when(userRepository.findByEmail("user@example.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("wrong_pwd", "encoded")).thenReturn(false);

        LoginRequest wrongPwdRequest = new LoginRequest("user@example.com", "wrong_pwd");
        InvalidRequestException ex = assertThrows(InvalidRequestException.class, () -> authService.login(wrongPwdRequest));
        assertEquals("Invalid email or password.", ex.getMessage());
    }

    @Test
    void loginRejectsBlockedOrInactiveUser() {
        User blockedUser = new User("Blocked", "blocked@example.com", "+919876543214", "encoded", UserRole.PASSENGER, UserStatus.BLOCKED);
        when(userRepository.findByEmail("blocked@example.com")).thenReturn(Optional.of(blockedUser));
        when(passwordEncoder.matches("Password123", "encoded")).thenReturn(true);

        InvalidRequestException ex = assertThrows(
                InvalidRequestException.class,
                () -> authService.login(new LoginRequest("blocked@example.com", "Password123"))
        );
        assertEquals("Account is blocked. Please contact support.", ex.getMessage());
    }

    @Test
    void refreshTokenRotationWorksAndRevokesOldToken() {
        User user = new User("User", "u@example.com", "+919876543215", "encoded", UserRole.PASSENGER, UserStatus.ACTIVE);
        String rawToken = "raw_sample_refresh_token_123";
        String tokenHash = RefreshTokenService.hashToken(rawToken);

        RefreshToken refreshToken = new RefreshToken(user, tokenHash, Instant.now().plusSeconds(3600));
        when(refreshTokenRepository.findByTokenHash(tokenHash)).thenReturn(Optional.of(refreshToken));
        when(jwtService.generateAccessToken(user)).thenReturn("new_access_token");
        when(jwtService.getAccessTokenExpirationMs()).thenReturn(900000L);

        AuthResponse refreshed = authService.refresh(new RefreshTokenRequest(rawToken));

        assertNotNull(refreshed);
        assertEquals("new_access_token", refreshed.accessToken());
        assertTrue(refreshToken.isRevoked());
        assertNotNull(refreshToken.getReplacedByTokenHash());
    }
}
