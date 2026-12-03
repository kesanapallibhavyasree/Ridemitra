package com.ridemitra.backend.service;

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
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

/**
 * Service providing authenticated Admin identity lookup and real-time platform statistics.
 */
@Service
public class AdminDashboardService {

    private final AdminIdentityResolver adminIdentityResolver;
    private final UserRepository userRepository;
    private final PassengerProfileRepository passengerProfileRepository;
    private final DriverProfileRepository driverProfileRepository;
    private final VehicleRepository vehicleRepository;

    public AdminDashboardService(
            AdminIdentityResolver adminIdentityResolver,
            UserRepository userRepository,
            PassengerProfileRepository passengerProfileRepository,
            DriverProfileRepository driverProfileRepository,
            VehicleRepository vehicleRepository
    ) {
        this.adminIdentityResolver = adminIdentityResolver;
        this.userRepository = userRepository;
        this.passengerProfileRepository = passengerProfileRepository;
        this.driverProfileRepository = driverProfileRepository;
        this.vehicleRepository = vehicleRepository;
    }

    @Transactional(readOnly = true)
    public AdminUserResponse getCurrentAdminProfile(String adminEmail) {
        User admin = adminIdentityResolver.resolveActiveAdmin(adminEmail);
        return AdminUserResponse.from(admin);
    }

    @Transactional(readOnly = true)
    public AdminDashboardStatsResponse getDashboardStats(String adminEmail) {
        adminIdentityResolver.resolveActiveAdmin(adminEmail);

        LocalDate today = LocalDate.now();
        return new AdminDashboardStatsResponse(
                userRepository.count(),
                userRepository.countByRole(UserRole.PASSENGER),
                userRepository.countByRole(UserRole.DRIVER),
                userRepository.countByRole(UserRole.ADMIN),
                userRepository.countByStatus(UserStatus.ACTIVE),
                userRepository.countByStatus(UserStatus.PENDING),
                userRepository.countByStatus(UserStatus.INACTIVE),
                userRepository.countByStatus(UserStatus.BLOCKED),
                passengerProfileRepository.countByIdentityVerifiedTrue(),
                driverProfileRepository.countByVerificationStatus(DriverVerificationStatus.PENDING_REVIEW),
                driverProfileRepository.countByVerificationStatus(DriverVerificationStatus.UPLOADED),
                driverProfileRepository.countByVerificationStatus(DriverVerificationStatus.APPROVED),
                driverProfileRepository.countByVerificationStatus(DriverVerificationStatus.REJECTED),
                driverProfileRepository.countByVerificationStatus(DriverVerificationStatus.SUSPENDED),
                driverProfileRepository.countByVerificationStatus(DriverVerificationStatus.EXPIRED),
                driverProfileRepository.countByAvailableTrue(),
                vehicleRepository.count(),
                driverProfileRepository.countDriversWithMissingOrExpiredLicense(today),
                vehicleRepository.countVehiclesWithExpiredDocuments(today),
                passengerProfileRepository.sumCompletedRides(),
                driverProfileRepository.sumCompletedRides(),
                false,
                false,
                "Bookings and payments domain entities are scheduled for later backend phases; "
                        + "ride totals above reflect current passenger and driver profile aggregates."
        );
    }
}
