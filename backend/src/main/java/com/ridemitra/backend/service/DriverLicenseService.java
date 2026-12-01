package com.ridemitra.backend.service;

import com.ridemitra.backend.dto.DriverLicenseRequest;
import com.ridemitra.backend.dto.DriverLicenseResponse;
import com.ridemitra.backend.entity.DriverProfile;
import com.ridemitra.backend.exception.InvalidRequestException;
import com.ridemitra.backend.exception.ResourceNotFoundException;
import com.ridemitra.backend.repository.DriverProfileRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Locale;

/**
 * Service managing authenticated driver driving licence viewing, submission, and renewal updates.
 * Any modification to driving licence details automatically places the driver back into
 * {@code PENDING_REVIEW} verification status and disables dispatch availability.
 */
@Service
public class DriverLicenseService {

    private final DriverIdentityResolver driverIdentityResolver;
    private final DriverProfileRepository driverProfileRepository;

    public DriverLicenseService(
            DriverIdentityResolver driverIdentityResolver,
            DriverProfileRepository driverProfileRepository
    ) {
        this.driverIdentityResolver = driverIdentityResolver;
        this.driverProfileRepository = driverProfileRepository;
    }

    @Transactional(readOnly = true)
    public DriverLicenseResponse getLicense(String authenticatedEmail) {
        DriverIdentityResolver.DriverAccountContext context =
                driverIdentityResolver.resolveAuthenticatedDriver(authenticatedEmail);
        DriverProfile profile = context.profile();

        if (profile.getLicenseNumber() == null || profile.getLicenseNumber().isBlank()) {
            throw new ResourceNotFoundException("Driving licence details have not been submitted.");
        }

        return toResponse(profile);
    }

    @Transactional
    public DriverLicenseResponse submitLicense(String authenticatedEmail, DriverLicenseRequest request) {
        return saveOrUpdateLicense(authenticatedEmail, request);
    }

    @Transactional
    public DriverLicenseResponse updateLicense(String authenticatedEmail, DriverLicenseRequest request) {
        return saveOrUpdateLicense(authenticatedEmail, request);
    }

    private DriverLicenseResponse saveOrUpdateLicense(String authenticatedEmail, DriverLicenseRequest request) {
        DriverIdentityResolver.DriverAccountContext context =
                driverIdentityResolver.resolveAuthenticatedDriver(authenticatedEmail);
        DriverProfile profile = context.profile();

        String normalizedLicenseNumber = driverIdentityResolver.trimAndValidateLength(
                request.licenseNumber(), 5, 50, "Driving license number"
        ).toUpperCase(Locale.ROOT);
        String normalizedCategory = driverIdentityResolver.trimAndValidateLength(
                request.licenseCategory(), 2, 60, "Driving license category"
        );

        LocalDate today = LocalDate.now();
        if (request.licenseExpiryDate().isBefore(today)) {
            throw new InvalidRequestException("Driving license has expired and cannot be accepted.");
        }
        if (request.licenseIssueDate() != null) {
            if (request.licenseIssueDate().isAfter(today)) {
                throw new InvalidRequestException("Driving license issue date cannot be in the future.");
            }
            if (!request.licenseIssueDate().isBefore(request.licenseExpiryDate())) {
                throw new InvalidRequestException("Driving license issue date must be before the expiry date.");
            }
        }

        boolean licenseChanged = profile.getLicenseNumber() == null
                || !normalizedLicenseNumber.equalsIgnoreCase(profile.getLicenseNumber());
        if (licenseChanged && driverProfileRepository.existsByLicenseNumber(normalizedLicenseNumber)) {
            throw new InvalidRequestException("Driving license number is already registered.");
        }

        profile.setLicenseNumber(normalizedLicenseNumber);
        profile.setLicenseCategory(normalizedCategory);
        profile.setLicenseIssueDate(request.licenseIssueDate());
        profile.setLicenseExpiryDate(request.licenseExpiryDate());
        profile.setLicenseFrontDocumentUrl(
                driverIdentityResolver.normalizeOptionalUrl(request.licenseFrontDocumentUrl())
        );
        profile.setLicenseBackDocumentUrl(
                driverIdentityResolver.normalizeOptionalUrl(request.licenseBackDocumentUrl())
        );

        // Enforce compliance rule: drivers cannot keep APPROVED status after altering licence details
        profile.resetVerificationForReReview("Driving licence submitted/updated; pending admin verification.");

        DriverProfile persisted = driverProfileRepository.save(profile);
        return toResponse(persisted != null ? persisted : profile);
    }

    private DriverLicenseResponse toResponse(DriverProfile profile) {
        return new DriverLicenseResponse(
                profile.getId(),
                profile.getLicenseNumber(),
                profile.getLicenseCategory(),
                profile.getLicenseIssueDate(),
                profile.getLicenseExpiryDate(),
                profile.getLicenseFrontDocumentUrl(),
                profile.getLicenseBackDocumentUrl(),
                profile.isLicenseExpired(LocalDate.now()),
                profile.getVerificationStatus()
        );
    }
}
