package com.ridemitra.backend.service;

import com.ridemitra.backend.dto.AdminDriverDetailResponse;
import com.ridemitra.backend.entity.AdminActivityLog;
import com.ridemitra.backend.entity.DriverProfile;
import com.ridemitra.backend.entity.User;
import com.ridemitra.backend.entity.Vehicle;
import com.ridemitra.backend.entity.enums.AdminActionType;
import com.ridemitra.backend.entity.enums.DriverVerificationStatus;
import com.ridemitra.backend.entity.enums.UserRole;
import com.ridemitra.backend.entity.enums.UserStatus;
import com.ridemitra.backend.entity.enums.VehicleCategory;
import com.ridemitra.backend.exception.InvalidRequestException;
import com.ridemitra.backend.repository.AdminActivityLogRepository;
import com.ridemitra.backend.repository.DriverProfileRepository;
import com.ridemitra.backend.repository.UserRepository;
import com.ridemitra.backend.repository.VehicleRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminDriverVerificationServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private DriverProfileRepository driverProfileRepository;

    @Mock
    private VehicleRepository vehicleRepository;

    @Mock
    private AdminActivityLogRepository adminActivityLogRepository;

    private AdminDriverVerificationService adminDriverVerificationService;
    private User adminUser;
    private User driverUser;
    private DriverProfile driverProfile;
    private Vehicle validVehicle;

    @BeforeEach
    void setUp() {
        AdminIdentityResolver resolver = new AdminIdentityResolver(userRepository);
        AdminActivityService activityService = new AdminActivityService(adminActivityLogRepository, resolver);
        DriverIdentityResolver driverResolver = new DriverIdentityResolver(userRepository, driverProfileRepository);
        DriverVerificationService verificationService = new DriverVerificationService(driverResolver, vehicleRepository);

        adminDriverVerificationService = new AdminDriverVerificationService(
                resolver,
                driverProfileRepository,
                userRepository,
                vehicleRepository,
                verificationService,
                activityService
        );

        adminUser = new User("Admin", "admin@ridemitra.com", "+919800000001", "hash", UserRole.ADMIN, UserStatus.ACTIVE);
        ReflectionTestUtils.setField(adminUser, "id", 1L);

        driverUser = new User("Vikram Singh", "vikram@ridemitra.com", "+919833333333", "hash", UserRole.DRIVER, UserStatus.PENDING);
        ReflectionTestUtils.setField(driverUser, "id", 15L);

        driverProfile = new DriverProfile(driverUser, "DL0420230009999", LocalDate.now().plusYears(4));
        driverProfile.setPanNumber("ABCDE1234F");
        ReflectionTestUtils.setField(driverProfile, "id", 150L);

        validVehicle = new Vehicle(
                driverProfile,
                "DL01AB1234",
                "Toyota",
                "Innova Crysta",
                2023,
                VehicleCategory.SUV,
                6,
                4,
                "RC99887766",
                "INS-2026-001",
                LocalDate.now().plusMonths(9),
                LocalDate.now().plusMonths(6)
        );
        ReflectionTestUtils.setField(validVehicle, "id", 500L);
    }

    @Test
    void approvesPendingDriverActivatesAccountSetsReviewerAndMasksPan() {
        when(userRepository.findByEmail("admin@ridemitra.com")).thenReturn(Optional.of(adminUser));
        when(driverProfileRepository.findByIdWithUser(150L)).thenReturn(Optional.of(driverProfile));
        when(vehicleRepository.findByDriverProfileId(150L)).thenReturn(Optional.of(validVehicle));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        when(driverProfileRepository.save(any(DriverProfile.class))).thenAnswer(inv -> inv.getArgument(0));

        AdminDriverDetailResponse response = adminDriverVerificationService.approveDriver(
                "admin@ridemitra.com",
                150L,
                "All KYC and vehicle documents verified."
        );

        assertEquals(UserStatus.ACTIVE, response.accountStatus());
        assertEquals(DriverVerificationStatus.APPROVED, response.verification().verificationStatus());
        assertTrue(response.verification().canAcceptRides());
        assertEquals(1L, response.reviewedByAdminId());
        assertEquals("XXXXXX234F", response.panNumberMasked());
        assertNotNull(response.verification().verifiedAt());

        ArgumentCaptor<AdminActivityLog> logCaptor = ArgumentCaptor.forClass(AdminActivityLog.class);
        verify(adminActivityLogRepository).save(logCaptor.capture());
        assertEquals(AdminActionType.DRIVER_APPROVED, logCaptor.getValue().getAction());
    }

    @Test
    void preventsApprovingDriverWithExpiredLicenseOrExpiredVehicleDocuments() {
        driverProfile.setLicenseExpiryDate(LocalDate.now().minusDays(2));

        when(userRepository.findByEmail("admin@ridemitra.com")).thenReturn(Optional.of(adminUser));
        when(driverProfileRepository.findByIdWithUser(150L)).thenReturn(Optional.of(driverProfile));
        when(vehicleRepository.findByDriverProfileId(150L)).thenReturn(Optional.of(validVehicle));

        assertThrows(
                InvalidRequestException.class,
                () -> adminDriverVerificationService.approveDriver("admin@ridemitra.com", 150L, "Approve")
        );

        driverProfile.setLicenseExpiryDate(LocalDate.now().plusYears(2));
        validVehicle.setInsuranceExpiryDate(LocalDate.now().minusDays(1));

        assertThrows(
                InvalidRequestException.class,
                () -> adminDriverVerificationService.approveDriver("admin@ridemitra.com", 150L, "Approve")
        );
    }

    @Test
    void rejectsDriverWithMandatoryRemarksAndDisablesAvailability() {
        when(userRepository.findByEmail("admin@ridemitra.com")).thenReturn(Optional.of(adminUser));
        when(driverProfileRepository.findByIdWithUser(150L)).thenReturn(Optional.of(driverProfile));
        when(driverProfileRepository.save(any(DriverProfile.class))).thenAnswer(inv -> inv.getArgument(0));
        when(vehicleRepository.findByDriverProfileId(150L)).thenReturn(Optional.empty());

        AdminDriverDetailResponse response = adminDriverVerificationService.rejectDriver(
                "admin@ridemitra.com",
                150L,
                "Driving licence front image is blurry and unreadable."
        );

        assertEquals(DriverVerificationStatus.REJECTED, response.verification().verificationStatus());
        assertFalse(response.verification().available());
        assertNull(response.verification().verifiedAt());
        assertEquals(
                "Driving licence front image is blurry and unreadable.",
                response.verification().verificationRemarks()
        );
    }

    @Test
    void suspendsDriverAndLogsSuspensionAction() {
        driverUser.setStatus(UserStatus.ACTIVE);
        driverProfile.approve("Initially verified", java.time.Instant.now());
        driverProfile.setAvailable(true);

        when(userRepository.findByEmail("admin@ridemitra.com")).thenReturn(Optional.of(adminUser));
        when(driverProfileRepository.findByIdWithUser(150L)).thenReturn(Optional.of(driverProfile));
        when(driverProfileRepository.save(any(DriverProfile.class))).thenAnswer(inv -> inv.getArgument(0));
        when(vehicleRepository.findByDriverProfileId(150L)).thenReturn(Optional.of(validVehicle));

        AdminDriverDetailResponse response = adminDriverVerificationService.suspendDriver(
                "admin@ridemitra.com",
                150L,
                "Commercial permit document discrepancy under audit."
        );

        assertEquals(DriverVerificationStatus.SUSPENDED, response.verification().verificationStatus());
        assertFalse(response.verification().available());
        assertFalse(response.verification().canAcceptRides());

        ArgumentCaptor<AdminActivityLog> logCaptor = ArgumentCaptor.forClass(AdminActivityLog.class);
        verify(adminActivityLogRepository).save(logCaptor.capture());
        assertEquals(AdminActionType.DRIVER_SUSPENDED, logCaptor.getValue().getAction());
    }
}
