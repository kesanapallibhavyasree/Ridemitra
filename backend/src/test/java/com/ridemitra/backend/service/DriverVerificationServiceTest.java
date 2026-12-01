package com.ridemitra.backend.service;

import com.ridemitra.backend.dto.DriverVerificationStatusResponse;
import com.ridemitra.backend.entity.DriverProfile;
import com.ridemitra.backend.entity.User;
import com.ridemitra.backend.entity.Vehicle;
import com.ridemitra.backend.entity.enums.DriverVerificationStatus;
import com.ridemitra.backend.entity.enums.UserRole;
import com.ridemitra.backend.entity.enums.UserStatus;
import com.ridemitra.backend.entity.enums.VehicleCategory;
import com.ridemitra.backend.repository.DriverProfileRepository;
import com.ridemitra.backend.repository.UserRepository;
import com.ridemitra.backend.repository.VehicleRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DriverVerificationServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private DriverProfileRepository driverProfileRepository;

    @Mock
    private VehicleRepository vehicleRepository;

    private DriverVerificationService driverVerificationService;

    @BeforeEach
    void setUp() {
        DriverIdentityResolver resolver = new DriverIdentityResolver(userRepository, driverProfileRepository);
        driverVerificationService = new DriverVerificationService(resolver, vehicleRepository);
    }

    @Test
    void pendingDriverCannotAcceptRides() {
        User pendingDriver = new User("Rajesh", "driver@example.com", "+919876543210", "hash", UserRole.DRIVER, UserStatus.PENDING);
        ReflectionTestUtils.setField(pendingDriver, "id", 1L);
        DriverProfile profile = new DriverProfile(pendingDriver, "KA01-20200012345", LocalDate.now().plusYears(3));
        ReflectionTestUtils.setField(profile, "id", 10L);

        when(userRepository.findByEmail("driver@example.com")).thenReturn(Optional.of(pendingDriver));
        when(driverProfileRepository.findByUserId(1L)).thenReturn(Optional.of(profile));
        when(vehicleRepository.findByDriverProfileId(10L)).thenReturn(Optional.empty());

        DriverVerificationStatusResponse status = driverVerificationService.getVerificationStatus("driver@example.com");

        assertEquals(DriverVerificationStatus.PENDING_REVIEW, status.verificationStatus());
        assertFalse(status.canAcceptRides());
        assertFalse(status.vehicleRegistered());
        assertFalse(status.missingRequirements().isEmpty());

        assertThrows(
                AccessDeniedException.class,
                () -> driverVerificationService.assertDriverEligibleForRides("driver@example.com")
        );
    }

    @Test
    void approvedDriverWithExpiredVehicleDocumentsIsBlockedFromAcceptingRides() {
        User activeDriver = new User("Rajesh", "driver@example.com", "+919876543210", "hash", UserRole.DRIVER, UserStatus.ACTIVE);
        ReflectionTestUtils.setField(activeDriver, "id", 1L);
        DriverProfile profile = new DriverProfile(activeDriver, "KA01-20200012345", LocalDate.now().plusYears(3));
        ReflectionTestUtils.setField(profile, "id", 10L);
        profile.approve("Verified earlier", Instant.now());

        Vehicle expiredPucVehicle = new Vehicle(
                profile, "KA01MJ4829", "Toyota", "Etios", 2022, VehicleCategory.SEDAN,
                4, 3, "KA01MJ4829", "POL-1", LocalDate.now().plusYears(1), LocalDate.now().minusDays(1)
        );

        when(userRepository.findByEmail("driver@example.com")).thenReturn(Optional.of(activeDriver));
        when(driverProfileRepository.findByUserId(1L)).thenReturn(Optional.of(profile));
        when(vehicleRepository.findByDriverProfileId(10L)).thenReturn(Optional.of(expiredPucVehicle));

        DriverVerificationStatusResponse status = driverVerificationService.getVerificationStatus("driver@example.com");

        assertFalse(status.canAcceptRides());
        assertEquals(1, status.expiredDocuments().size());
        assertThrows(
                AccessDeniedException.class,
                () -> driverVerificationService.assertDriverEligibleForRides("driver@example.com")
        );
    }

    @Test
    void activeApprovedDriverWithValidDocumentsIsEligibleToAcceptRides() {
        User activeDriver = new User("Rajesh", "driver@example.com", "+919876543210", "hash", UserRole.DRIVER, UserStatus.ACTIVE);
        ReflectionTestUtils.setField(activeDriver, "id", 1L);
        DriverProfile profile = new DriverProfile(activeDriver, "KA01-20200012345", LocalDate.now().plusYears(3));
        ReflectionTestUtils.setField(profile, "id", 10L);
        profile.approve("Verified", Instant.now());

        Vehicle validVehicle = new Vehicle(
                profile, "KA01MJ4829", "Toyota", "Etios", 2022, VehicleCategory.SEDAN,
                4, 3, "KA01MJ4829", "POL-1", LocalDate.now().plusYears(1), LocalDate.now().plusMonths(6)
        );

        when(userRepository.findByEmail("driver@example.com")).thenReturn(Optional.of(activeDriver));
        when(driverProfileRepository.findByUserId(1L)).thenReturn(Optional.of(profile));
        when(vehicleRepository.findByDriverProfileId(10L)).thenReturn(Optional.of(validVehicle));

        DriverVerificationStatusResponse eligibility =
                driverVerificationService.assertDriverEligibleForRides("driver@example.com");

        assertTrue(eligibility.canAcceptRides());
        assertTrue(eligibility.eligibleForDispatch());
        assertTrue(eligibility.vehicleRegistered());
        assertTrue(eligibility.expiredDocuments().isEmpty());
        assertTrue(eligibility.missingRequirements().isEmpty());
    }
}
