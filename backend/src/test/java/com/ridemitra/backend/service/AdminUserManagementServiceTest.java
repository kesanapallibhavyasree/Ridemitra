package com.ridemitra.backend.service;

import com.ridemitra.backend.dto.AdminPassengerResponse;
import com.ridemitra.backend.dto.AdminUserResponse;
import com.ridemitra.backend.dto.PassengerIdentityVerificationRequest;
import com.ridemitra.backend.entity.AdminActivityLog;
import com.ridemitra.backend.entity.DriverProfile;
import com.ridemitra.backend.entity.PassengerProfile;
import com.ridemitra.backend.entity.User;
import com.ridemitra.backend.entity.enums.AdminActionType;
import com.ridemitra.backend.entity.enums.DriverVerificationStatus;
import com.ridemitra.backend.entity.enums.UserRole;
import com.ridemitra.backend.entity.enums.UserStatus;
import com.ridemitra.backend.exception.InvalidRequestException;
import com.ridemitra.backend.exception.ResourceNotFoundException;
import com.ridemitra.backend.repository.AdminActivityLogRepository;
import com.ridemitra.backend.repository.DriverProfileRepository;
import com.ridemitra.backend.repository.PassengerProfileRepository;
import com.ridemitra.backend.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminUserManagementServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private PassengerProfileRepository passengerProfileRepository;

    @Mock
    private DriverProfileRepository driverProfileRepository;

    @Mock
    private RefreshTokenService refreshTokenService;

    @Mock
    private AdminActivityLogRepository adminActivityLogRepository;

    private AdminUserManagementService adminUserManagementService;
    private User adminUser;

    @BeforeEach
    void setUp() {
        AdminIdentityResolver resolver = new AdminIdentityResolver(userRepository);
        AdminActivityService activityService = new AdminActivityService(adminActivityLogRepository, resolver);
        adminUserManagementService = new AdminUserManagementService(
                resolver,
                userRepository,
                passengerProfileRepository,
                driverProfileRepository,
                refreshTokenService,
                activityService
        );

        adminUser = new User(
                "Primary Admin",
                "admin@ridemitra.com",
                "+919800000001",
                "hash",
                UserRole.ADMIN,
                UserStatus.ACTIVE
        );
        ReflectionTestUtils.setField(adminUser, "id", 1L);
    }

    @Test
    void blockingDriverRevokesRefreshTokensTurnsDriverOfflineAndLogsActivity() {
        User driverUser = new User(
                "Suresh Rao",
                "driver@ridemitra.com",
                "+919811111111",
                "hash",
                UserRole.DRIVER,
                UserStatus.ACTIVE
        );
        ReflectionTestUtils.setField(driverUser, "id", 20L);

        DriverProfile driverProfile = new DriverProfile(driverUser, "KA0120220001234", LocalDate.now().plusYears(3));
        ReflectionTestUtils.setField(driverProfile, "id", 200L);
        driverProfile.approve("Verified", Instant.now());
        driverProfile.setAvailable(true);

        when(userRepository.findByEmail("admin@ridemitra.com")).thenReturn(Optional.of(adminUser));
        when(userRepository.findById(20L)).thenReturn(Optional.of(driverUser));
        when(userRepository.save(driverUser)).thenReturn(driverUser);
        when(driverProfileRepository.findByUserId(20L)).thenReturn(Optional.of(driverProfile));

        AdminUserResponse response = adminUserManagementService.blockUser(
                "admin@ridemitra.com",
                20L,
                "Repeated safety complaints from airport passengers."
        );

        assertEquals(UserStatus.BLOCKED, response.status());
        assertFalse(driverProfile.isAvailable());
        verify(refreshTokenService).revokeAllUserTokens(driverUser);
        verify(driverProfileRepository).save(driverProfile);

        ArgumentCaptor<AdminActivityLog> logCaptor = ArgumentCaptor.forClass(AdminActivityLog.class);
        verify(adminActivityLogRepository).save(logCaptor.capture());
        assertEquals(AdminActionType.USER_BLOCKED, logCaptor.getValue().getAction());
        assertEquals("ACTIVE", logCaptor.getValue().getPreviousState());
        assertEquals("BLOCKED", logCaptor.getValue().getNewState());
    }

    @Test
    void preventsAdminFromBlockingOrDeactivatingOwnAccount() {
        when(userRepository.findByEmail("admin@ridemitra.com")).thenReturn(Optional.of(adminUser));
        when(userRepository.findById(1L)).thenReturn(Optional.of(adminUser));

        assertThrows(
                InvalidRequestException.class,
                () -> adminUserManagementService.blockUser("admin@ridemitra.com", 1L, "Testing self-block protection.")
        );
        assertThrows(
                InvalidRequestException.class,
                () -> adminUserManagementService.deactivateUser("admin@ridemitra.com", 1L, "Self deactivation")
        );
    }

    @Test
    void preventsDeactivatingLastActiveAdminAccount() {
        User otherActiveAdmin = new User(
                "Second Admin",
                "admin2@ridemitra.com",
                "+919800000002",
                "hash",
                UserRole.ADMIN,
                UserStatus.ACTIVE
        );
        ReflectionTestUtils.setField(otherActiveAdmin, "id", 2L);

        when(userRepository.findByEmail("admin@ridemitra.com")).thenReturn(Optional.of(adminUser));
        when(userRepository.findById(2L)).thenReturn(Optional.of(otherActiveAdmin));
        when(userRepository.countByRoleAndStatus(UserRole.ADMIN, UserStatus.ACTIVE)).thenReturn(1L);

        assertThrows(
                InvalidRequestException.class,
                () -> adminUserManagementService.deactivateUser("admin@ridemitra.com", 2L, "Retiring admin")
        );
    }

    @Test
    void activatesBlockedAccountAndVerifiesPassengerIdentity() {
        User passengerUser = User.createPublicRegistration(
                "Ananya Sharma",
                "ananya@ridemitra.com",
                "+919822222222",
                "hash",
                UserRole.PASSENGER
        );
        ReflectionTestUtils.setField(passengerUser, "id", 30L);
        passengerUser.setStatus(UserStatus.INACTIVE);

        PassengerProfile profile = new PassengerProfile(passengerUser);
        ReflectionTestUtils.setField(profile, "id", 300L);

        when(userRepository.findByEmail("admin@ridemitra.com")).thenReturn(Optional.of(adminUser));
        when(userRepository.findById(30L)).thenReturn(Optional.of(passengerUser));
        when(userRepository.save(passengerUser)).thenReturn(passengerUser);
        when(passengerProfileRepository.findByUserIdWithUser(30L)).thenReturn(Optional.of(profile));
        when(passengerProfileRepository.save(any(PassengerProfile.class))).thenAnswer(inv -> inv.getArgument(0));

        AdminUserResponse activated = adminUserManagementService.activateUser("admin@ridemitra.com", 30L, "Appeal accepted");
        assertEquals(UserStatus.ACTIVE, activated.status());

        AdminPassengerResponse verified = adminUserManagementService.updatePassengerIdentityVerification(
                "admin@ridemitra.com",
                30L,
                new PassengerIdentityVerificationRequest(true, "Government ID verified at airport kiosk")
        );
        assertTrue(verified.identityVerified());
    }

    @Test
    void throwsResourceNotFoundForMissingUser() {
        when(userRepository.findByEmail("admin@ridemitra.com")).thenReturn(Optional.of(adminUser));
        when(userRepository.findById(999L)).thenReturn(Optional.empty());

        assertThrows(
                ResourceNotFoundException.class,
                () -> adminUserManagementService.activateUser("admin@ridemitra.com", 999L, null)
        );
    }
}
