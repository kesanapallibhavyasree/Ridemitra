package com.ridemitra.backend.service;

import com.ridemitra.backend.dto.AdminBookingPaymentSummaryResponse;
import com.ridemitra.backend.entity.enums.DriverVerificationStatus;
import com.ridemitra.backend.entity.enums.UserRole;
import com.ridemitra.backend.repository.DriverProfileRepository;
import com.ridemitra.backend.repository.PassengerProfileRepository;
import com.ridemitra.backend.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Service providing honest, database-backed summaries for Bookings and Payments modules
 * prior to full Booking/Ride/Payment domain implementation in later phases.
 */
@Service
public class AdminBookingPaymentService {

    private final AdminIdentityResolver adminIdentityResolver;
    private final UserRepository userRepository;
    private final PassengerProfileRepository passengerProfileRepository;
    private final DriverProfileRepository driverProfileRepository;

    public AdminBookingPaymentService(
            AdminIdentityResolver adminIdentityResolver,
            UserRepository userRepository,
            PassengerProfileRepository passengerProfileRepository,
            DriverProfileRepository driverProfileRepository
    ) {
        this.adminIdentityResolver = adminIdentityResolver;
        this.userRepository = userRepository;
        this.passengerProfileRepository = passengerProfileRepository;
        this.driverProfileRepository = driverProfileRepository;
    }

    @Transactional(readOnly = true)
    public AdminBookingPaymentSummaryResponse getBookingsSummary(String adminEmail) {
        return buildModuleSummary(
                adminEmail,
                "BOOKINGS",
                "Phase 5.9+ (Rides & Bookings)",
                "Individual airport ride bookings and trips are not yet modeled in the Phase 5.8 backend schema. "
                        + "Metrics below report verified passenger/driver profile aggregates.",
                "Planned booking rules: strict N-1 seat capacity, pickup radius matching, and 10% booking advance."
        );
    }

    @Transactional(readOnly = true)
    public AdminBookingPaymentSummaryResponse getPaymentsSummary(String adminEmail) {
        return buildModuleSummary(
                adminEmail,
                "PAYMENTS",
                "Phase 5.9+ (Payments & Settlements)",
                "Payment transactions, invoices, and settlements are not yet modeled in the Phase 5.8 backend schema. "
                        + "No fabricated payment records are returned.",
                "Planned payment rules: 10% platform commission, 10% advance charge, 5% cancellation refund (>1h before departure), 0% (<1h)."
        );
    }

    private AdminBookingPaymentSummaryResponse buildModuleSummary(
            String adminEmail,
            String module,
            String plannedPhase,
            String statusMessage,
            String policyNotes
    ) {
        adminIdentityResolver.resolveActiveAdmin(adminEmail);

        return new AdminBookingPaymentSummaryResponse(
                module,
                false,
                plannedPhase,
                statusMessage,
                userRepository.countByRole(UserRole.PASSENGER),
                driverProfileRepository.countByVerificationStatus(DriverVerificationStatus.APPROVED),
                driverProfileRepository.countByAvailableTrue(),
                passengerProfileRepository.sumCompletedRides(),
                driverProfileRepository.sumCompletedRides(),
                policyNotes
        );
    }
}
