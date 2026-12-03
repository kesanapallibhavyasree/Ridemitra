package com.ridemitra.backend.service;

import com.ridemitra.backend.dto.AdminBookingPaymentSummaryResponse;
import com.ridemitra.backend.dto.AdminDashboardStatsResponse;
import com.ridemitra.backend.dto.AdminUserResponse;
import com.ridemitra.backend.entity.User;
import com.ridemitra.backend.entity.enums.DriverVerificationStatus;
import com.ridemitra.backend.entity.enums.UserRole;
import com.ridemitra.backend.entity.enums.UserStatus;
import com.ridemitra.backend.repository.DriverProfileRepository;
import com.ridemitra.backend.repository.PassengerProfileRepository;
import com.ridemitra.backend.repository.UserRepository;
import com.ridemitra.backend.repository.VehicleRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminDashboardServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private PassengerProfileRepository passengerProfileRepository;

    @Mock
    private DriverProfileRepository driverProfileRepository;

    @Mock
    private VehicleRepository vehicleRepository;

    private AdminDashboardService adminDashboardService;
    private AdminBookingPaymentService adminBookingPaymentService;
    private User activeAdmin;

    @BeforeEach
    void setUp() {
        AdminIdentityResolver resolver = new AdminIdentityResolver(userRepository);
        adminDashboardService = new AdminDashboardService(
                resolver,
                userRepository,
                passengerProfileRepository,
                driverProfileRepository,
                vehicleRepository
        );
        adminBookingPaymentService = new AdminBookingPaymentService(
                resolver,
                userRepository,
                passengerProfileRepository,
                driverProfileRepository
        );

        activeAdmin = new User(
                "Platform Admin",
                "admin@ridemitra.com",
                "+919800000000",
                "hashed_pw",
                UserRole.ADMIN,
                UserStatus.ACTIVE
        );
        ReflectionTestUtils.setField(activeAdmin, "id", 1L);
    }

    @Test
    void returnsSanitizedCurrentAdminProfile() {
        when(userRepository.findByEmail("admin@ridemitra.com")).thenReturn(Optional.of(activeAdmin));

        AdminUserResponse response = adminDashboardService.getCurrentAdminProfile("ADMIN@ridemitra.com");

        assertEquals(1L, response.userId());
        assertEquals("admin@ridemitra.com", response.email());
        assertEquals(UserRole.ADMIN, response.role());
        assertEquals(UserStatus.ACTIVE, response.status());
    }

    @Test
    void aggregatesRealDashboardCountsAndReportsUnsupportedFutureModulesHonestly() {
        when(userRepository.findByEmail("admin@ridemitra.com")).thenReturn(Optional.of(activeAdmin));
        when(userRepository.count()).thenReturn(25L);
        when(userRepository.countByRole(UserRole.PASSENGER)).thenReturn(15L);
        when(userRepository.countByRole(UserRole.DRIVER)).thenReturn(8L);
        when(userRepository.countByRole(UserRole.ADMIN)).thenReturn(2L);
        when(userRepository.countByStatus(UserStatus.ACTIVE)).thenReturn(18L);
        when(userRepository.countByStatus(UserStatus.PENDING)).thenReturn(4L);
        when(userRepository.countByStatus(UserStatus.INACTIVE)).thenReturn(2L);
        when(userRepository.countByStatus(UserStatus.BLOCKED)).thenReturn(1L);
        when(passengerProfileRepository.countByIdentityVerifiedTrue()).thenReturn(9L);
        when(driverProfileRepository.countByVerificationStatus(DriverVerificationStatus.PENDING_REVIEW)).thenReturn(3L);
        when(driverProfileRepository.countByVerificationStatus(DriverVerificationStatus.UPLOADED)).thenReturn(1L);
        when(driverProfileRepository.countByVerificationStatus(DriverVerificationStatus.APPROVED)).thenReturn(2L);
        when(driverProfileRepository.countByVerificationStatus(DriverVerificationStatus.REJECTED)).thenReturn(1L);
        when(driverProfileRepository.countByVerificationStatus(DriverVerificationStatus.SUSPENDED)).thenReturn(1L);
        when(driverProfileRepository.countByVerificationStatus(DriverVerificationStatus.EXPIRED)).thenReturn(0L);
        when(driverProfileRepository.countByAvailableTrue()).thenReturn(1L);
        when(vehicleRepository.count()).thenReturn(6L);
        when(driverProfileRepository.countDriversWithMissingOrExpiredLicense(any(LocalDate.class))).thenReturn(1L);
        when(vehicleRepository.countVehiclesWithExpiredDocuments(any(LocalDate.class))).thenReturn(2L);
        when(passengerProfileRepository.sumCompletedRides()).thenReturn(42L);
        when(driverProfileRepository.sumCompletedRides()).thenReturn(42L);

        AdminDashboardStatsResponse stats = adminDashboardService.getDashboardStats("admin@ridemitra.com");

        assertEquals(25L, stats.totalUsers());
        assertEquals(15L, stats.totalPassengers());
        assertEquals(8L, stats.totalDrivers());
        assertEquals(2L, stats.totalAdmins());
        assertEquals(9L, stats.verifiedPassengers());
        assertEquals(3L, stats.pendingVerificationDrivers());
        assertEquals(2L, stats.approvedDrivers());
        assertEquals(6L, stats.registeredVehicles());
        assertEquals(2L, stats.vehiclesWithExpiredDocuments());
        assertEquals(42L, stats.totalCompletedPassengerRides());
        assertFalse(stats.bookingsSupported());
        assertFalse(stats.paymentsSupported());

        AdminBookingPaymentSummaryResponse paymentSummary =
                adminBookingPaymentService.getPaymentsSummary("admin@ridemitra.com");
        assertEquals("PAYMENTS", paymentSummary.module());
        assertFalse(paymentSummary.supportedInCurrentPhase());
        assertEquals(15L, paymentSummary.totalPassengers());
    }

    @Test
    void rejectsBlockedOrNonAdminAccounts() {
        User blockedAdmin = new User(
                "Blocked Admin",
                "blocked@ridemitra.com",
                "+919800000099",
                "hash",
                UserRole.ADMIN,
                UserStatus.BLOCKED
        );
        User passenger = User.createPublicRegistration(
                "Passenger",
                "passenger@ridemitra.com",
                "+919800000098",
                "hash",
                UserRole.PASSENGER
        );

        when(userRepository.findByEmail("blocked@ridemitra.com")).thenReturn(Optional.of(blockedAdmin));
        when(userRepository.findByEmail("passenger@ridemitra.com")).thenReturn(Optional.of(passenger));

        assertThrows(AccessDeniedException.class, () -> adminDashboardService.getDashboardStats("blocked@ridemitra.com"));
        assertThrows(AccessDeniedException.class, () -> adminDashboardService.getDashboardStats("passenger@ridemitra.com"));
    }
}
