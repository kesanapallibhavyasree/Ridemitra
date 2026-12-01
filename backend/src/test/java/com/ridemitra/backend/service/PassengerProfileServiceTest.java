package com.ridemitra.backend.service;

import com.ridemitra.backend.dto.PassengerProfileResponse;
import com.ridemitra.backend.dto.UpdatePassengerProfileRequest;
import com.ridemitra.backend.entity.PassengerProfile;
import com.ridemitra.backend.entity.User;
import com.ridemitra.backend.entity.enums.UserRole;
import com.ridemitra.backend.entity.enums.UserStatus;
import com.ridemitra.backend.exception.InvalidRequestException;
import com.ridemitra.backend.exception.ResourceNotFoundException;
import com.ridemitra.backend.repository.PassengerProfileRepository;
import com.ridemitra.backend.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PassengerProfileServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private PassengerProfileRepository passengerProfileRepository;

    private PassengerProfileService passengerProfileService;

    @BeforeEach
    void setUp() {
        passengerProfileService = new PassengerProfileService(userRepository, passengerProfileRepository);
    }

    @Test
    void getCurrentPassengerProfileReturnsDetailsForAuthenticatedPassenger() {
        User passenger = createPassengerUser(1L, "Sneha Patel", "sneha@example.com", "+919876543210", UserStatus.ACTIVE);
        PassengerProfile profile = createPassengerProfile(10L, passenger);

        when(userRepository.findByEmail("sneha@example.com")).thenReturn(Optional.of(passenger));
        when(passengerProfileRepository.findByUserId(1L)).thenReturn(Optional.of(profile));

        PassengerProfileResponse response = passengerProfileService.getCurrentPassengerProfile("Sneha@Example.com");

        assertEquals(1L, response.userId());
        assertEquals(10L, response.profileId());
        assertEquals("Sneha Patel", response.fullName());
        assertEquals("sneha@example.com", response.email());
        assertEquals("+919876543210", response.phoneNumber());
        assertEquals(UserRole.PASSENGER, response.role());
        assertEquals(UserStatus.ACTIVE, response.status());
        assertEquals("DEL", response.preferredAirportCode());
        assertEquals("Rajesh Patel", response.emergencyContactName());
        assertEquals("+919811122233", response.emergencyContactPhone());
        assertFalse(response.identityVerified());
        assertEquals(new BigDecimal("4.90"), response.averageRating());
        assertEquals(3, response.completedRidesCount());
    }

    @Test
    void getCurrentPassengerProfileThrowsWhenProfileIsMissing() {
        User passenger = createPassengerUser(1L, "Sneha Patel", "sneha@example.com", "+919876543210", UserStatus.ACTIVE);
        when(userRepository.findByEmail("sneha@example.com")).thenReturn(Optional.of(passenger));
        when(passengerProfileRepository.findByUserId(1L)).thenReturn(Optional.empty());

        ResourceNotFoundException ex = assertThrows(
                ResourceNotFoundException.class,
                () -> passengerProfileService.getCurrentPassengerProfile("sneha@example.com")
        );

        assertEquals("Passenger profile not found for the authenticated user.", ex.getMessage());
    }

    @Test
    void getCurrentPassengerProfileRejectsNonPassengerOrBlockedUser() {
        User driver = new User("Driver User", "driver@example.com", "+919876543211", "hashed", UserRole.DRIVER, UserStatus.ACTIVE);
        ReflectionTestUtils.setField(driver, "id", 2L);
        when(userRepository.findByEmail("driver@example.com")).thenReturn(Optional.of(driver));

        assertThrows(
                AccessDeniedException.class,
                () -> passengerProfileService.getCurrentPassengerProfile("driver@example.com")
        );

        User blocked = createPassengerUser(3L, "Blocked User", "blocked@example.com", "+919876543212", UserStatus.BLOCKED);
        when(userRepository.findByEmail("blocked@example.com")).thenReturn(Optional.of(blocked));

        assertThrows(
                AccessDeniedException.class,
                () -> passengerProfileService.getCurrentPassengerProfile("blocked@example.com")
        );
    }

    @Test
    void updateCurrentPassengerProfileUpdatesPermittedFieldsWithoutTouchingSensitiveFields() {
        User passenger = createPassengerUser(1L, "Sneha Patel", "sneha@example.com", "+919876543210", UserStatus.ACTIVE);
        PassengerProfile profile = createPassengerProfile(10L, passenger);

        when(userRepository.findByEmail("sneha@example.com")).thenReturn(Optional.of(passenger));
        when(passengerProfileRepository.findByUserId(1L)).thenReturn(Optional.of(profile));
        when(userRepository.existsByPhoneNumber("+919876500000")).thenReturn(false);
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        when(passengerProfileRepository.save(any(PassengerProfile.class))).thenAnswer(inv -> inv.getArgument(0));

        UpdatePassengerProfileRequest request = new UpdatePassengerProfileRequest(
                "  Sneha V. Patel  ",
                "+919876500000",
                "blr",
                "  Meera Patel ",
                "+919822233344"
        );

        PassengerProfileResponse response = passengerProfileService.updateCurrentPassengerProfile(
                "sneha@example.com",
                request
        );

        assertEquals("Sneha V. Patel", response.fullName());
        assertEquals("+919876500000", response.phoneNumber());
        assertEquals("BLR", response.preferredAirportCode());
        assertEquals("Meera Patel", response.emergencyContactName());
        assertEquals("+919822233344", response.emergencyContactPhone());

        // Sensitive fields remain intact
        assertEquals("sneha@example.com", passenger.getEmail());
        assertEquals("bcrypt_hash_secret", passenger.getPasswordHash());
        assertEquals(UserRole.PASSENGER, passenger.getRole());
        assertEquals(UserStatus.ACTIVE, passenger.getStatus());
        assertFalse(profile.isIdentityVerified());
        assertEquals(new BigDecimal("4.90"), profile.getAverageRating());
        assertEquals(3, profile.getCompletedRidesCount());
    }

    @Test
    void updateCurrentPassengerProfileRejectsDuplicatePhoneUsedByAnotherUser() {
        User passenger = createPassengerUser(1L, "Sneha Patel", "sneha@example.com", "+919876543210", UserStatus.ACTIVE);
        PassengerProfile profile = createPassengerProfile(10L, passenger);

        when(userRepository.findByEmail("sneha@example.com")).thenReturn(Optional.of(passenger));
        when(passengerProfileRepository.findByUserId(1L)).thenReturn(Optional.of(profile));
        when(userRepository.existsByPhoneNumber("+919999999999")).thenReturn(true);

        UpdatePassengerProfileRequest request = new UpdatePassengerProfileRequest(
                "Sneha Patel",
                "+919999999999",
                "DEL",
                null,
                null
        );

        InvalidRequestException ex = assertThrows(
                InvalidRequestException.class,
                () -> passengerProfileService.updateCurrentPassengerProfile("sneha@example.com", request)
        );

        assertEquals("Phone number is already in use.", ex.getMessage());
        verify(passengerProfileRepository, never()).save(any());
    }

    @Test
    void updateCurrentPassengerProfileAllowsKeepingOwnPhoneAndRejectsEmptyOrTrimmedShortValues() {
        User passenger = createPassengerUser(1L, "Sneha Patel", "sneha@example.com", "+919876543210", UserStatus.ACTIVE);
        PassengerProfile profile = createPassengerProfile(10L, passenger);

        when(userRepository.findByEmail("sneha@example.com")).thenReturn(Optional.of(passenger));
        when(passengerProfileRepository.findByUserId(1L)).thenReturn(Optional.of(profile));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        when(passengerProfileRepository.save(any(PassengerProfile.class))).thenAnswer(inv -> inv.getArgument(0));

        PassengerProfileResponse keptPhoneResponse = passengerProfileService.updateCurrentPassengerProfile(
                "sneha@example.com",
                new UpdatePassengerProfileRequest(null, "+919876543210", "bom", null, null)
        );
        assertEquals("+919876543210", keptPhoneResponse.phoneNumber());
        assertEquals("BOM", keptPhoneResponse.preferredAirportCode());
        verify(userRepository, never()).existsByPhoneNumber(any());

        assertThrows(
                InvalidRequestException.class,
                () -> passengerProfileService.updateCurrentPassengerProfile(
                        "sneha@example.com",
                        new UpdatePassengerProfileRequest(null, null, null, null, null)
                )
        );

        assertThrows(
                InvalidRequestException.class,
                () -> passengerProfileService.updateCurrentPassengerProfile(
                        "sneha@example.com",
                        new UpdatePassengerProfileRequest(" A ", null, null, null, null)
                )
        );
    }

    private User createPassengerUser(Long id, String name, String email, String phone, UserStatus status) {
        User user = new User(name, email, phone, "bcrypt_hash_secret", UserRole.PASSENGER, status);
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }

    private PassengerProfile createPassengerProfile(Long profileId, User user) {
        PassengerProfile profile = new PassengerProfile(user);
        ReflectionTestUtils.setField(profile, "id", profileId);
        profile.setPreferredAirportCode("DEL");
        profile.setEmergencyContactName("Rajesh Patel");
        profile.setEmergencyContactPhone("+919811122233");
        profile.setIdentityVerified(false);
        profile.setAverageRating(new BigDecimal("4.90"));
        profile.setCompletedRidesCount(3);
        return profile;
    }
}
