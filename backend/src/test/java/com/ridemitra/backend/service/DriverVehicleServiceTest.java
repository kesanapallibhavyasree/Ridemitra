package com.ridemitra.backend.service;

import com.ridemitra.backend.dto.VehicleRequest;
import com.ridemitra.backend.dto.VehicleResponse;
import com.ridemitra.backend.entity.DriverProfile;
import com.ridemitra.backend.entity.User;
import com.ridemitra.backend.entity.Vehicle;
import com.ridemitra.backend.entity.enums.DriverVerificationStatus;
import com.ridemitra.backend.entity.enums.UserRole;
import com.ridemitra.backend.entity.enums.UserStatus;
import com.ridemitra.backend.entity.enums.VehicleCategory;
import com.ridemitra.backend.exception.InvalidRequestException;
import com.ridemitra.backend.exception.ResourceNotFoundException;
import com.ridemitra.backend.repository.DriverProfileRepository;
import com.ridemitra.backend.repository.UserRepository;
import com.ridemitra.backend.repository.VehicleRepository;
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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DriverVehicleServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private DriverProfileRepository driverProfileRepository;

    @Mock
    private VehicleRepository vehicleRepository;

    private DriverVehicleService driverVehicleService;

    @BeforeEach
    void setUp() {
        DriverIdentityResolver resolver = new DriverIdentityResolver(userRepository, driverProfileRepository);
        driverVehicleService = new DriverVehicleService(resolver, driverProfileRepository, vehicleRepository);
    }

    @Test
    void addVehicleEnforcesNMinusOneRuleAndPreventsDuplicates() {
        User driver = createDriver();
        DriverProfile profile = createProfile(driver);

        when(userRepository.findByEmail("driver@example.com")).thenReturn(Optional.of(driver));
        when(driverProfileRepository.findByUserId(1L)).thenReturn(Optional.of(profile));
        when(vehicleRepository.existsByDriverProfileId(10L)).thenReturn(false);
        when(vehicleRepository.existsByRegistrationNumber("KA01MJ4829")).thenReturn(false);
        when(vehicleRepository.save(any(Vehicle.class))).thenAnswer(inv -> {
            Vehicle saved = inv.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 100L);
            return saved;
        });

        VehicleRequest request = validVehicleRequest("ka 01 mj 4829", 6);
        VehicleResponse response = driverVehicleService.addVehicle("driver@example.com", request);

        assertEquals(100L, response.vehicleId());
        assertEquals("KA01MJ4829", response.registrationNumber());
        assertEquals(6, response.passengerCapacityExclDriver());
        assertEquals(5, response.allowedRideMitraCapacity());
        assertFalse(response.hasExpiredDocuments());

        when(vehicleRepository.existsByDriverProfileId(10L)).thenReturn(true);
        assertThrows(
                InvalidRequestException.class,
                () -> driverVehicleService.addVehicle("driver@example.com", request)
        );
    }

    @Test
    void addVehicleRejectsExpiredInsuranceOrPuc() {
        User driver = createDriver();
        DriverProfile profile = createProfile(driver);

        when(userRepository.findByEmail("driver@example.com")).thenReturn(Optional.of(driver));
        when(driverProfileRepository.findByUserId(1L)).thenReturn(Optional.of(profile));
        when(vehicleRepository.existsByDriverProfileId(10L)).thenReturn(false);
        when(vehicleRepository.existsByRegistrationNumber("KA01MJ4829")).thenReturn(false);

        VehicleRequest expiredInsurance = new VehicleRequest(
                "KA01MJ4829", "Toyota", "Etios", 2022, VehicleCategory.SEDAN, 4, 3,
                null, null, "KA01MJ4829", null, "POL-1", LocalDate.now().minusDays(1),
                null, LocalDate.now().plusYears(1), null, null, null, null, null
        );

        InvalidRequestException ex = assertThrows(
                InvalidRequestException.class,
                () -> driverVehicleService.addVehicle("driver@example.com", expiredInsurance)
        );
        assertEquals("Motor insurance has expired and cannot be accepted.", ex.getMessage());
    }

    @Test
    void getVehicleThrows404WhenMissingAndUpdateResetsApprovalWhenComplianceChanges() {
        User driver = createDriver();
        DriverProfile profile = createProfile(driver);
        profile.approve("Approved", Instant.now());
        profile.setAvailable(true);

        when(userRepository.findByEmail("driver@example.com")).thenReturn(Optional.of(driver));
        when(driverProfileRepository.findByUserId(1L)).thenReturn(Optional.of(profile));
        when(vehicleRepository.findByDriverProfileId(10L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> driverVehicleService.getVehicle("driver@example.com"));

        Vehicle existing = new Vehicle(
                profile, "KA01MJ4829", "Toyota", "Etios", 2022, VehicleCategory.SEDAN,
                4, 3, "KA01MJ4829", "POL-1", LocalDate.now().plusYears(1), LocalDate.now().plusMonths(6)
        );
        ReflectionTestUtils.setField(existing, "id", 100L);
        when(vehicleRepository.findByDriverProfileId(10L)).thenReturn(Optional.of(existing));
        when(vehicleRepository.existsByRegistrationNumber("KA05AB9999")).thenReturn(false);
        when(vehicleRepository.save(any(Vehicle.class))).thenAnswer(inv -> inv.getArgument(0));

        VehicleResponse updated = driverVehicleService.updateVehicle(
                "driver@example.com",
                validVehicleRequest("KA05AB9999", 7)
        );

        assertEquals("KA05AB9999", updated.registrationNumber());
        assertEquals(6, updated.allowedRideMitraCapacity());
        assertEquals(DriverVerificationStatus.PENDING_REVIEW, profile.getVerificationStatus());
        assertFalse(profile.isAvailable());
        verify(driverProfileRepository).save(profile);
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

    private VehicleRequest validVehicleRequest(String plate, int seats) {
        return new VehicleRequest(
                plate,
                "Toyota",
                "Innova",
                2023,
                VehicleCategory.SUV,
                seats,
                4,
                "https://cdn.ridemitra.in/front.jpg",
                "https://cdn.ridemitra.in/rear.jpg",
                "RC-889900",
                "https://cdn.ridemitra.in/rc.pdf",
                "BAJAJ-POL-889",
                LocalDate.now().plusYears(1),
                "https://cdn.ridemitra.in/ins.pdf",
                LocalDate.now().plusMonths(6),
                "https://cdn.ridemitra.in/puc.pdf",
                LocalDate.now().plusYears(1),
                null,
                LocalDate.now().plusYears(1),
                null
        );
    }
}
