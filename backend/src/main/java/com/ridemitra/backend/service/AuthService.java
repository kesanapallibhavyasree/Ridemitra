package com.ridemitra.backend.service;

import com.ridemitra.backend.dto.AuthResponse;
import com.ridemitra.backend.dto.DriverRegistrationRequest;
import com.ridemitra.backend.dto.LoginRequest;
import com.ridemitra.backend.dto.PassengerRegistrationRequest;
import com.ridemitra.backend.dto.RefreshTokenRequest;
import com.ridemitra.backend.dto.UserSummaryResponse;
import com.ridemitra.backend.entity.DriverProfile;
import com.ridemitra.backend.entity.PassengerProfile;
import com.ridemitra.backend.entity.User;
import com.ridemitra.backend.entity.enums.UserRole;
import com.ridemitra.backend.entity.enums.UserStatus;
import com.ridemitra.backend.exception.InvalidRequestException;
import com.ridemitra.backend.repository.DriverProfileRepository;
import com.ridemitra.backend.repository.PassengerProfileRepository;
import com.ridemitra.backend.repository.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

/**
 * Service orchestrating user registration, authentication, token rotation, and logout.
 */
@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PassengerProfileRepository passengerProfileRepository;
    private final DriverProfileRepository driverProfileRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final RefreshTokenService refreshTokenService;

    public AuthService(
            UserRepository userRepository,
            PassengerProfileRepository passengerProfileRepository,
            DriverProfileRepository driverProfileRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            RefreshTokenService refreshTokenService
    ) {
        this.userRepository = userRepository;
        this.passengerProfileRepository = passengerProfileRepository;
        this.driverProfileRepository = driverProfileRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.refreshTokenService = refreshTokenService;
    }

    @Transactional
    public AuthResponse registerPassenger(PassengerRegistrationRequest request) {
        String normalizedEmail = normalizeEmail(request.email());
        validateUniqueEmailAndPhone(normalizedEmail, request.phoneNumber());

        User user = new User(
                request.fullName(),
                normalizedEmail,
                request.phoneNumber(),
                passwordEncoder.encode(request.password()),
                UserRole.PASSENGER,
                UserStatus.ACTIVE // Passenger accounts become ACTIVE upon registration
        );
        User savedUser = userRepository.save(user);

        PassengerProfile passengerProfile = new PassengerProfile(savedUser);
        passengerProfileRepository.save(passengerProfile);

        return createAuthResponse(savedUser);
    }

    @Transactional
    public AuthResponse registerDriver(DriverRegistrationRequest request) {
        String normalizedEmail = normalizeEmail(request.email());
        validateUniqueEmailAndPhone(normalizedEmail, request.phoneNumber());

        if (driverProfileRepository.existsByLicenseNumber(request.licenseNumber())) {
            throw new InvalidRequestException("Driving license number is already registered.");
        }

        User user = new User(
                request.fullName(),
                normalizedEmail,
                request.phoneNumber(),
                passwordEncoder.encode(request.password()),
                UserRole.DRIVER,
                UserStatus.PENDING // Driver accounts begin in PENDING status until verified
        );
        User savedUser = userRepository.save(user);

        DriverProfile driverProfile = new DriverProfile(savedUser, request.licenseNumber(), request.licenseExpiryDate());
        driverProfileRepository.save(driverProfile);

        return createAuthResponse(savedUser);
    }

    @Transactional
    public AuthResponse login(LoginRequest request) {
        String normalizedEmail = normalizeEmail(request.email());
        User user = userRepository.findByEmail(normalizedEmail)
                .orElseThrow(() -> new InvalidRequestException("Invalid email or password."));

        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new InvalidRequestException("Invalid email or password.");
        }

        if (user.getStatus() == UserStatus.BLOCKED) {
            throw new InvalidRequestException("Account is blocked. Please contact support.");
        }

        if (user.getStatus() == UserStatus.INACTIVE) {
            throw new InvalidRequestException("Account is inactive. Please contact support.");
        }

        return createAuthResponse(user);
    }

    @Transactional
    public AuthResponse refresh(RefreshTokenRequest request) {
        RefreshTokenService.RefreshTokenResult result = refreshTokenService.rotateRefreshToken(request.refreshToken());
        User user = result.user();

        if (user.getStatus() == UserStatus.BLOCKED || user.getStatus() == UserStatus.INACTIVE) {
            throw new InvalidRequestException("Account status does not permit session renewal.");
        }

        String newAccessToken = jwtService.generateAccessToken(user);
        return new AuthResponse(
                newAccessToken,
                result.newRawRefreshToken(),
                jwtService.getAccessTokenExpirationMs(),
                toUserSummary(user)
        );
    }

    @Transactional
    public void logout(RefreshTokenRequest request) {
        if (request != null && request.refreshToken() != null && !request.refreshToken().isBlank()) {
            refreshTokenService.revokeRefreshToken(request.refreshToken());
        }
    }

    private void validateUniqueEmailAndPhone(String email, String phoneNumber) {
        if (userRepository.existsByEmail(email)) {
            throw new InvalidRequestException("Email address is already in use.");
        }
        if (userRepository.existsByPhoneNumber(phoneNumber)) {
            throw new InvalidRequestException("Phone number is already in use.");
        }
    }

    private AuthResponse createAuthResponse(User user) {
        String accessToken = jwtService.generateAccessToken(user);
        String refreshToken = refreshTokenService.createRefreshToken(user);

        return new AuthResponse(
                accessToken,
                refreshToken,
                jwtService.getAccessTokenExpirationMs(),
                toUserSummary(user)
        );
    }

    public UserSummaryResponse toUserSummary(User user) {
        return new UserSummaryResponse(
                user.getId(),
                user.getFullName(),
                user.getEmail(),
                user.getPhoneNumber(),
                user.getRole(),
                user.getStatus()
        );
    }

    private String normalizeEmail(String email) {
        return email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }
}
