package com.ridemitra.backend.service;

import com.ridemitra.backend.dto.DriverVerificationStatusResponse;
import com.ridemitra.backend.entity.DriverProfile;
import com.ridemitra.backend.entity.User;
import com.ridemitra.backend.entity.Vehicle;
import com.ridemitra.backend.entity.enums.DriverVerificationStatus;
import com.ridemitra.backend.entity.enums.UserStatus;
import com.ridemitra.backend.repository.VehicleRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Service evaluating driver verification status, regulatory document validity,
 * and ride-acceptance eligibility.
 */
@Service
public class DriverVerificationService {

    private final DriverIdentityResolver driverIdentityResolver;
    private final VehicleRepository vehicleRepository;

    public DriverVerificationService(
            DriverIdentityResolver driverIdentityResolver,
            VehicleRepository vehicleRepository
    ) {
        this.driverIdentityResolver = driverIdentityResolver;
        this.vehicleRepository = vehicleRepository;
    }

    @Transactional(readOnly = true)
    public DriverVerificationStatusResponse getVerificationStatus(String authenticatedEmail) {
        DriverIdentityResolver.DriverAccountContext context =
                driverIdentityResolver.resolveAuthenticatedDriver(authenticatedEmail);
        return evaluateVerificationForContext(context.user(), context.profile());
    }

    /**
     * Authoritative guard ensuring only verified, active drivers with valid non-expired
     * driving licence and registered vehicle regulatory documents can go available or accept rides.
     */
    @Transactional(readOnly = true)
    public DriverVerificationStatusResponse assertDriverEligibleForRides(String authenticatedEmail) {
        DriverVerificationStatusResponse status = getVerificationStatus(authenticatedEmail);
        if (!status.canAcceptRides()) {
            String reason = status.missingRequirements().isEmpty()
                    ? "Driver verification is incomplete."
                    : String.join(" ", status.missingRequirements());
            throw new AccessDeniedException(
                    "Driver is not eligible to accept rides or go online until verified: " + reason
            );
        }
        return status;
    }

    public DriverVerificationStatusResponse evaluateVerificationForContext(User user, DriverProfile profile) {
        Vehicle vehicle = profile.getId() != null
                ? vehicleRepository.findByDriverProfileId(profile.getId()).orElse(null)
                : null;
        return evaluateVerification(user, profile, vehicle, LocalDate.now());
    }

    public DriverVerificationStatusResponse evaluateVerification(
            User user,
            DriverProfile profile,
            Vehicle vehicle,
            LocalDate referenceDate
    ) {
        LocalDate effectiveDate = referenceDate != null ? referenceDate : LocalDate.now();
        boolean licenseExpired = profile.getLicenseExpiryDate() == null || profile.isLicenseExpired(effectiveDate);

        List<String> expiredDocuments = new ArrayList<>();
        if (profile.getLicenseExpiryDate() != null && profile.isLicenseExpired(effectiveDate)) {
            expiredDocuments.add("Driving Licence expired on " + profile.getLicenseExpiryDate());
        }
        if (vehicle != null) {
            expiredDocuments.addAll(vehicle.getExpiredDocuments(effectiveDate));
        }

        List<String> missingRequirements = new ArrayList<>();
        if (user.getStatus() != UserStatus.ACTIVE) {
            missingRequirements.add("Driver account status must be ACTIVE (current: " + user.getStatus() + ").");
        }
        if (profile.getVerificationStatus() != DriverVerificationStatus.APPROVED) {
            missingRequirements.add(
                    "Compliance verification status must be APPROVED (current: " + profile.getVerificationStatus() + ")."
            );
        }
        if (profile.getLicenseExpiryDate() == null) {
            missingRequirements.add("Driving licence expiry date must be submitted.");
        }
        if (vehicle == null) {
            missingRequirements.add("A commercial vehicle must be registered before accepting rides.");
        }
        if (!expiredDocuments.isEmpty()) {
            missingRequirements.add("Expired regulatory documents must be renewed and re-verified.");
        }

        boolean eligibleForDispatch = profile.isEligibleForDispatch(effectiveDate);
        boolean canAcceptRides = missingRequirements.isEmpty() && expiredDocuments.isEmpty() && eligibleForDispatch;

        return new DriverVerificationStatusResponse(
                profile.getId(),
                user.getStatus(),
                profile.getVerificationStatus(),
                profile.isAvailable(),
                eligibleForDispatch,
                canAcceptRides,
                licenseExpired,
                vehicle != null,
                expiredDocuments,
                missingRequirements,
                profile.getVerificationRemarks(),
                profile.getVerifiedAt()
        );
    }
}
