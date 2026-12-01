package com.ridemitra.backend.service;

import com.ridemitra.backend.dto.DriverAvailabilityRequest;
import com.ridemitra.backend.dto.DriverProfileResponse;
import com.ridemitra.backend.dto.DriverVerificationStatusResponse;
import com.ridemitra.backend.dto.UpdateDriverProfileRequest;
import com.ridemitra.backend.entity.DriverProfile;
import com.ridemitra.backend.entity.User;
import com.ridemitra.backend.entity.enums.DriverVerificationStatus;
import com.ridemitra.backend.entity.enums.UserRole;
import com.ridemitra.backend.entity.enums.UserStatus;
import com.ridemitra.backend.exception.InvalidRequestException;
import com.ridemitra.backend.repository.DriverProfileRepository;
import com.ridemitra.backend.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DriverProfileServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private DriverProfileRepository driverProfileRepository;

    @Mock
    private DriverVerificationService driverVerificationService;

    private DriverIdentityResolver driverIdentityResolver;
    private DriverProfileService driverProfileService;

    @BeforeEach
    void setUp() {
        driverIdentityResolver = new DriverIdentityResolver(userRepository, driverProfileRepository);
        driverProfileService = new DriverProfileService(
                driverIdentityResolver,
                userRepository,
                driverProfileRepository,
                driverVerificationService
        );
    }

    @Test
    void getCurrentDriverProfileReturnsMaskedPanAndDetails() {
        User driver = createDriverUser(UserStatus.ACTIVE);
        DriverProfile profile = createDriverProfile(driver);
        profile.setPanNumber("ABCDE1234F");

        when(userRepository.findByEmail("driver@example.com")).thenReturn(Optional.of(driver));
        when(driverProfileRepository.findByUserId(1L)).thenReturn(Optional.of(profile));
        when(driverVerificationService.evaluateVerificationForContext(driver, profile))
                .thenReturn(ineligibleStatus());

        DriverProfileResponse response = driverProfileService.getCurrentDriverProfile("Driver@Example.com");

        assertEquals("Rajesh Kumar", response.fullName());
        assertEquals("driver@example.com", response.email());
        assertEquals("XXXXXX234F", response.panNumberMasked());
        assertFalse(response.eligibleForBookings());
    }

    @Test
    void updateCurrentDriverProfileValidatesAgeAndUpdatesPermittedFields() {
        User driver = createDriverUser(UserStatus.ACTIVE);
        DriverProfile profile = createDriverProfile(driver);

        when(userRepository.findByEmail("driver@example.com")).thenReturn(Optional.of(driver));
        when(driverProfileRepository.findByUserId(1L)).thenReturn(Optional.of(profile));
        when(userRepository.existsByPhoneNumber("+919800001122")).thenReturn(false);
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        when(driverProfileRepository.save(any(DriverProfile.class))).thenAnswer(inv -> inv.getArgument(0));
        when(driverVerificationService.evaluateVerificationForContext(any(), any()))
                .thenReturn(ineligibleStatus());

        UpdateDriverProfileRequest request = new UpdateDriverProfileRequest(
                "Rajesh K. Sharma",
                "+919800001122",
                LocalDate.of(1990, 5, 10),
                "42 Airport Road, Bengaluru",
                "Sunita Sharma",
                "+919845011223",
                "abcde1234f"
        );

        DriverProfileResponse response = driverProfileService.updateCurrentDriverProfile("driver@example.com", request);

        assertEquals("Rajesh K. Sharma", response.fullName());
        assertEquals("+919800001122", response.phoneNumber());
        assertEquals(LocalDate.of(1990, 5, 10), response.dateOfBirth());
        assertEquals("XXXXXX234F", response.panNumberMasked());
        assertEquals(UserRole.DRIVER, driver.getRole());
        assertEquals(UserStatus.ACTIVE, driver.getStatus());

        UpdateDriverProfileRequest underage = new UpdateDriverProfileRequest(
                null, null, LocalDate.now().minusYears(16), null, null, null, null
        );
        assertThrows(
                InvalidRequestException.class,
                () -> driverProfileService.updateCurrentDriverProfile("driver@example.com", underage)
        );
    }

    @Test
    void updateAvailabilityBlocksUnverifiedDriversAndAllowsVerifiedDrivers() {
        User driver = createDriverUser(UserStatus.ACTIVE);
        DriverProfile profile = createDriverProfile(driver);

        when(userRepository.findByEmail("driver@example.com")).thenReturn(Optional.of(driver));
        when(driverProfileRepository.findByUserId(1L)).thenReturn(Optional.of(profile));
        when(driverVerificationService.evaluateVerificationForContext(driver, profile))
                .thenReturn(ineligibleStatus());

        assertThrows(
                AccessDeniedException.class,
                () -> driverProfileService.updateAvailability("driver@example.com", new DriverAvailabilityRequest(true))
        );

        profile.approve("Compliance verified", Instant.now());
        DriverVerificationStatusResponse eligible = new DriverVerificationStatusResponse(
                10L, UserStatus.ACTIVE, DriverVerificationStatus.APPROVED,
                false, true, true, false, true, List.of(), List.of(), "Verified", Instant.now()
        );
        when(driverVerificationService.evaluateVerificationForContext(driver, profile)).thenReturn(eligible);
        when(driverProfileRepository.save(any(DriverProfile.class))).thenAnswer(inv -> inv.getArgument(0));

        DriverProfileResponse updated = driverProfileService.updateAvailability(
                "driver@example.com", new DriverAvailabilityRequest(true)
        );
        assertTrue(updated.available());
    }

    private User createDriverUser(UserStatus status) {
        User user = new User("Rajesh Kumar", "driver@example.com", "+919876543210", "hash", UserRole.DRIVER, status);
        ReflectionTestUtils.setField(user, "id", 1L);
        return user;
    }

    private DriverProfile createDriverProfile(User user) {
        DriverProfile profile = new DriverProfile(user, "KA01-20200012345", LocalDate.now().plusYears(3));
        ReflectionTestUtils.setField(profile, "id", 10L);
        return profile;
    }

    private DriverVerificationStatusResponse ineligibleStatus() {
        return new DriverVerificationStatusResponse(
                10L,
                UserStatus.ACTIVE,
                DriverVerificationStatus.PENDING_REVIEW,
                false,
                false,
                false,
                false,
                false,
                List.of(),
                List.of("Compliance verification status must be APPROVED."),
                null,
                null
        );
    }
}
