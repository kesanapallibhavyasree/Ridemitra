package com.ridemitra.backend.service;

import com.ridemitra.backend.dto.DriverAvailabilityRequest;
import com.ridemitra.backend.dto.DriverProfileResponse;
import com.ridemitra.backend.dto.DriverVerificationStatusResponse;
import com.ridemitra.backend.dto.UpdateDriverProfileRequest;
import com.ridemitra.backend.entity.DriverProfile;
import com.ridemitra.backend.entity.User;
import com.ridemitra.backend.exception.InvalidRequestException;
import com.ridemitra.backend.repository.DriverProfileRepository;
import com.ridemitra.backend.repository.UserRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Locale;

/**
 * Service managing authenticated driver profile retrieval, permitted profile updates,
 * and dispatch availability toggling.
 */
@Service
public class DriverProfileService {

    private final DriverIdentityResolver driverIdentityResolver;
    private final UserRepository userRepository;
    private final DriverProfileRepository driverProfileRepository;
    private final DriverVerificationService driverVerificationService;

    public DriverProfileService(
            DriverIdentityResolver driverIdentityResolver,
            UserRepository userRepository,
            DriverProfileRepository driverProfileRepository,
            DriverVerificationService driverVerificationService
    ) {
        this.driverIdentityResolver = driverIdentityResolver;
        this.userRepository = userRepository;
        this.driverProfileRepository = driverProfileRepository;
        this.driverVerificationService = driverVerificationService;
    }

    @Transactional(readOnly = true)
    public DriverProfileResponse getCurrentDriverProfile(String authenticatedEmail) {
        DriverIdentityResolver.DriverAccountContext context =
                driverIdentityResolver.resolveAuthenticatedDriver(authenticatedEmail);
        DriverVerificationStatusResponse verification =
                driverVerificationService.evaluateVerificationForContext(context.user(), context.profile());
        return toResponse(context.user(), context.profile(), verification.canAcceptRides());
    }

    @Transactional
    public DriverProfileResponse updateCurrentDriverProfile(
            String authenticatedEmail,
            UpdateDriverProfileRequest request
    ) {
        if (request == null || !hasUpdatableField(request)) {
            throw new InvalidRequestException("At least one driver profile field must be provided for update.");
        }

        DriverIdentityResolver.DriverAccountContext context =
                driverIdentityResolver.resolveAuthenticatedDriver(authenticatedEmail);
        User user = context.user();
        DriverProfile profile = context.profile();

        boolean userModified = false;

        if (request.fullName() != null) {
            String normalizedName = driverIdentityResolver.trimAndValidateLength(
                    request.fullName(), 2, 100, "Full name"
            );
            user.setFullName(normalizedName);
            userModified = true;
        }

        if (request.phoneNumber() != null) {
            String normalizedPhone = request.phoneNumber().trim();
            if (!normalizedPhone.equals(user.getPhoneNumber())
                    && userRepository.existsByPhoneNumber(normalizedPhone)) {
                throw new InvalidRequestException("Phone number is already in use.");
            }
            user.setPhoneNumber(normalizedPhone);
            userModified = true;
        }

        if (request.dateOfBirth() != null) {
            validateMinimumAge(request.dateOfBirth());
            profile.setDateOfBirth(request.dateOfBirth());
        }

        if (request.residentialAddress() != null) {
            String normalizedAddress = driverIdentityResolver.trimAndValidateLength(
                    request.residentialAddress(), 5, 255, "Residential address"
            );
            profile.setResidentialAddress(normalizedAddress);
        }

        if (request.emergencyContactName() != null) {
            String normalizedEmergencyName = driverIdentityResolver.trimAndValidateLength(
                    request.emergencyContactName(), 2, 100, "Emergency contact name"
            );
            profile.setEmergencyContactName(normalizedEmergencyName);
        }

        if (request.emergencyContactPhone() != null) {
            profile.setEmergencyContactPhone(request.emergencyContactPhone().trim());
        }

        if (request.panNumber() != null) {
            profile.setPanNumber(request.panNumber().trim().toUpperCase(Locale.ROOT));
        }

        User savedUser = user;
        if (userModified) {
            User persistedUser = userRepository.save(user);
            if (persistedUser != null) {
                savedUser = persistedUser;
            }
        }

        DriverProfile persistedProfile = driverProfileRepository.save(profile);
        DriverProfile savedProfile = persistedProfile != null ? persistedProfile : profile;
        DriverVerificationStatusResponse verification =
                driverVerificationService.evaluateVerificationForContext(savedUser, savedProfile);

        return toResponse(savedUser, savedProfile, verification.canAcceptRides());
    }

    @Transactional
    public DriverProfileResponse updateAvailability(
            String authenticatedEmail,
            DriverAvailabilityRequest request
    ) {
        if (request == null || request.available() == null) {
            throw new InvalidRequestException("Availability flag is required.");
        }

        DriverIdentityResolver.DriverAccountContext context =
                driverIdentityResolver.resolveAuthenticatedDriver(authenticatedEmail);
        User user = context.user();
        DriverProfile profile = context.profile();
        DriverVerificationStatusResponse verification =
                driverVerificationService.evaluateVerificationForContext(user, profile);

        if (Boolean.TRUE.equals(request.available())) {
            if (!verification.canAcceptRides()) {
                String reason = verification.missingRequirements().isEmpty()
                        ? "Driver verification is incomplete."
                        : String.join(" ", verification.missingRequirements());
                throw new AccessDeniedException(
                        "Driver cannot go online or accept rides until verified: " + reason
                );
            }
            profile.setAvailable(true);
        } else {
            profile.setAvailable(false);
        }

        DriverProfile persisted = driverProfileRepository.save(profile);
        DriverProfile savedProfile = persisted != null ? persisted : profile;

        return toResponse(user, savedProfile, verification.canAcceptRides());
    }

    private void validateMinimumAge(LocalDate dateOfBirth) {
        if (dateOfBirth.isAfter(LocalDate.now().minusYears(18))) {
            throw new InvalidRequestException("Driver must be at least 18 years of age.");
        }
    }

    private boolean hasUpdatableField(UpdateDriverProfileRequest request) {
        return request.fullName() != null
                || request.phoneNumber() != null
                || request.dateOfBirth() != null
                || request.residentialAddress() != null
                || request.emergencyContactName() != null
                || request.emergencyContactPhone() != null
                || request.panNumber() != null;
    }

    private DriverProfileResponse toResponse(User user, DriverProfile profile, boolean eligibleForBookings) {
        return new DriverProfileResponse(
                user.getId(),
                profile.getId(),
                user.getFullName(),
                user.getEmail(),
                user.getPhoneNumber(),
                user.getRole(),
                user.getStatus(),
                profile.getDateOfBirth(),
                profile.getResidentialAddress(),
                profile.getEmergencyContactName(),
                profile.getEmergencyContactPhone(),
                profile.getMaskedPanNumber(),
                profile.getVerificationStatus(),
                profile.isAvailable(),
                eligibleForBookings,
                profile.getAverageRating(),
                profile.getCompletedRidesCount(),
                profile.getCreatedAt(),
                profile.getUpdatedAt()
        );
    }
}
