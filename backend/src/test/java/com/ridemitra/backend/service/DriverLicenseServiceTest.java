package com.ridemitra.backend.service;

import com.ridemitra.backend.dto.DriverLicenseRequest;
import com.ridemitra.backend.dto.DriverLicenseResponse;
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
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DriverLicenseServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private DriverProfileRepository driverProfileRepository;

    private DriverLicenseService driverLicenseService;

    @BeforeEach
    void setUp() {
        DriverIdentityResolver resolver = new DriverIdentityResolver(userRepository, driverProfileRepository);
        driverLicenseService = new DriverLicenseService(resolver, driverProfileRepository);
    }

    @Test
    void getLicenseReturnsCurrentDrivingLicenseDetails() {
        User driver = createDriver();
        DriverProfile profile = createProfile(driver);
        profile.setLicenseCategory("Commercial / LMV Transport");
        profile.setLicenseIssueDate(LocalDate.of(2020, 3, 15));

        when(userRepository.findByEmail("driver@example.com")).thenReturn(Optional.of(driver));
        when(driverProfileRepository.findByUserId(1L)).thenReturn(Optional.of(profile));

        DriverLicenseResponse response = driverLicenseService.getLicense("driver@example.com");

        assertEquals("KA01-20200012345", response.licenseNumber());
        assertEquals("Commercial / LMV Transport", response.licenseCategory());
        assertFalse(response.expired());
        assertEquals(DriverVerificationStatus.PENDING_REVIEW, response.verificationStatus());
    }

    @Test
    void updateLicenseResetsApprovedStatusToPendingReviewAndDisablesAvailability() {
        User driver = createDriver();
        DriverProfile profile = createProfile(driver);
        profile.approve("Previously approved", Instant.now());
        profile.setAvailable(true);

        when(userRepository.findByEmail("driver@example.com")).thenReturn(Optional.of(driver));
        when(driverProfileRepository.findByUserId(1L)).thenReturn(Optional.of(profile));
        when(driverProfileRepository.existsByLicenseNumber("KA01-20250099999")).thenReturn(false);
        when(driverProfileRepository.save(any(DriverProfile.class))).thenAnswer(inv -> inv.getArgument(0));

        DriverLicenseRequest request = new DriverLicenseRequest(
                "ka01-20250099999",
                "Commercial / LMV Transport",
                LocalDate.of(2025, 1, 10),
                LocalDate.now().plusYears(8),
                "https://cdn.ridemitra.in/dl_front.jpg",
                "https://cdn.ridemitra.in/dl_back.jpg"
        );

        DriverLicenseResponse response = driverLicenseService.updateLicense("driver@example.com", request);

        assertEquals("KA01-20250099999", response.licenseNumber());
        assertEquals(DriverVerificationStatus.PENDING_REVIEW, response.verificationStatus());
        assertEquals(DriverVerificationStatus.PENDING_REVIEW, profile.getVerificationStatus());
        assertFalse(profile.isAvailable());
        assertNull(profile.getVerifiedAt());
    }

    @Test
    void submitLicenseRejectsExpiredLicenseDuplicateNumberAndInvalidIssueDate() {
        User driver = createDriver();
        DriverProfile profile = createProfile(driver);

        when(userRepository.findByEmail("driver@example.com")).thenReturn(Optional.of(driver));
        when(driverProfileRepository.findByUserId(1L)).thenReturn(Optional.of(profile));

        DriverLicenseRequest expired = new DriverLicenseRequest(
                "KA01-20200012345", "Commercial", LocalDate.of(2015, 1, 1),
                LocalDate.now().minusDays(1), null, null
        );
        assertThrows(InvalidRequestException.class, () -> driverLicenseService.submitLicense("driver@example.com", expired));

        DriverLicenseRequest badIssueDate = new DriverLicenseRequest(
                "KA01-20200012345", "Commercial", LocalDate.now().minusDays(1),
                LocalDate.now().minusDays(2), null, null
        );
        assertThrows(InvalidRequestException.class, () -> driverLicenseService.submitLicense("driver@example.com", badIssueDate));

        when(driverProfileRepository.existsByLicenseNumber("DL01-DUPLICATE")).thenReturn(true);
        DriverLicenseRequest duplicate = new DriverLicenseRequest(
                "DL01-DUPLICATE", "Commercial", LocalDate.of(2022, 1, 1),
                LocalDate.now().plusYears(3), null, null
        );
        InvalidRequestException ex = assertThrows(
                InvalidRequestException.class,
                () -> driverLicenseService.updateLicense("driver@example.com", duplicate)
        );
        assertEquals("Driving license number is already registered.", ex.getMessage());
    }

    private User createDriver() {
        User user = new User("Rajesh Kumar", "driver@example.com", "+919876543210", "hash", UserRole.DRIVER, UserStatus.ACTIVE);
        ReflectionTestUtils.setField(user, "id", 1L);
        return user;
    }

    private DriverProfile createProfile(User user) {
        DriverProfile profile = new DriverProfile(user, "KA01-20200012345", LocalDate.now().plusYears(3));
        ReflectionTestUtils.setField(profile, "id", 10L);
        return profile;
    }
}
