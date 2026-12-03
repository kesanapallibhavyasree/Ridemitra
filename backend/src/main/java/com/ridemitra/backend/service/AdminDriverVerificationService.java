package com.ridemitra.backend.service;

import com.ridemitra.backend.dto.AdminDriverDetailResponse;
import com.ridemitra.backend.dto.AdminDriverSummaryResponse;
import com.ridemitra.backend.dto.DriverLicenseResponse;
import com.ridemitra.backend.dto.DriverVerificationStatusResponse;
import com.ridemitra.backend.dto.PagedResponse;
import com.ridemitra.backend.dto.VehicleResponse;
import com.ridemitra.backend.entity.DriverProfile;
import com.ridemitra.backend.entity.User;
import com.ridemitra.backend.entity.Vehicle;
import com.ridemitra.backend.entity.enums.AdminActionType;
import com.ridemitra.backend.entity.enums.DriverVerificationStatus;
import com.ridemitra.backend.entity.enums.UserStatus;
import com.ridemitra.backend.exception.InvalidRequestException;
import com.ridemitra.backend.exception.ResourceNotFoundException;
import com.ridemitra.backend.repository.DriverProfileRepository;
import com.ridemitra.backend.repository.UserRepository;
import com.ridemitra.backend.repository.VehicleRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Service handling administrative driver inspection, verification queue filtering,
 * approval, rejection with remarks, and compliance suspension.
 */
@Service
public class AdminDriverVerificationService {

    private static final EnumSet<DriverVerificationStatus> DEFAULT_VERIFICATION_QUEUE_STATUSES =
            EnumSet.of(DriverVerificationStatus.PENDING_REVIEW, DriverVerificationStatus.UPLOADED);

    private final AdminIdentityResolver adminIdentityResolver;
    private final DriverProfileRepository driverProfileRepository;
    private final UserRepository userRepository;
    private final VehicleRepository vehicleRepository;
    private final DriverVerificationService driverVerificationService;
    private final AdminActivityService adminActivityService;

    public AdminDriverVerificationService(
            AdminIdentityResolver adminIdentityResolver,
            DriverProfileRepository driverProfileRepository,
            UserRepository userRepository,
            VehicleRepository vehicleRepository,
            DriverVerificationService driverVerificationService,
            AdminActivityService adminActivityService
    ) {
        this.adminIdentityResolver = adminIdentityResolver;
        this.driverProfileRepository = driverProfileRepository;
        this.userRepository = userRepository;
        this.vehicleRepository = vehicleRepository;
        this.driverVerificationService = driverVerificationService;
        this.adminActivityService = adminActivityService;
    }

    @Transactional(readOnly = true)
    public PagedResponse<AdminDriverSummaryResponse> listDrivers(
            String adminEmail,
            DriverVerificationStatus verificationStatus,
            UserStatus accountStatus,
            Boolean available,
            String search,
            int page,
            int size
    ) {
        adminIdentityResolver.resolveActiveAdmin(adminEmail);
        Collection<DriverVerificationStatus> statuses = verificationStatus != null
                ? Set.of(verificationStatus)
                : EnumSet.allOf(DriverVerificationStatus.class);
        return queryDriverSummaries(statuses, accountStatus, available, search, page, size);
    }

    @Transactional(readOnly = true)
    public PagedResponse<AdminDriverSummaryResponse> listVerificationApplications(
            String adminEmail,
            DriverVerificationStatus verificationStatus,
            String search,
            int page,
            int size
    ) {
        adminIdentityResolver.resolveActiveAdmin(adminEmail);
        Collection<DriverVerificationStatus> statuses = verificationStatus != null
                ? Set.of(verificationStatus)
                : DEFAULT_VERIFICATION_QUEUE_STATUSES;
        return queryDriverSummaries(statuses, null, null, search, page, size);
    }

    @Transactional(readOnly = true)
    public AdminDriverDetailResponse getDriverDetailsByUserId(String adminEmail, Long userId) {
        adminIdentityResolver.resolveActiveAdmin(adminEmail);
        if (userId == null) {
            throw new InvalidRequestException("Driver user ID is required.");
        }
        DriverProfile profile = driverProfileRepository.findByUserIdWithUser(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Driver profile not found for user ID: " + userId));
        return buildDriverDetailResponse(profile, findVehicleForProfile(profile));
    }

    @Transactional
    public AdminDriverDetailResponse approveDriver(
            String adminEmail,
            Long driverProfileId,
            String optionalRemarks
    ) {
        User admin = adminIdentityResolver.resolveActiveAdmin(adminEmail);
        DriverProfile profile = findDriverProfileById(driverProfileId);
        User driverUser = profile.getUser();

        if (driverUser.getStatus() == UserStatus.BLOCKED) {
            throw new InvalidRequestException("Blocked driver account cannot be approved until activated.");
        }
        if (driverUser.getStatus() == UserStatus.INACTIVE) {
            throw new InvalidRequestException("Inactive driver account cannot be approved until activated.");
        }

        LocalDate today = LocalDate.now();
        Vehicle vehicle = findVehicleForProfile(profile);
        if (vehicle != null) {
            List<String> expiredVehicleDocs = vehicle.getExpiredDocuments(today);
            if (!expiredVehicleDocs.isEmpty()) {
                throw new InvalidRequestException(
                        "Cannot approve driver with expired vehicle documents: " + String.join("; ", expiredVehicleDocs)
                );
            }
        }

        String remarks = adminIdentityResolver.normalizeOptionalRemarks(optionalRemarks);
        String previousState = profile.getVerificationStatus().name() + "/" + driverUser.getStatus().name();

        profile.approve(remarks, Instant.now());
        profile.setReviewedByAdminId(admin.getId());

        if (driverUser.getStatus() == UserStatus.PENDING) {
            driverUser.setStatus(UserStatus.ACTIVE);
            userRepository.save(driverUser);
        }
        DriverProfile savedProfile = driverProfileRepository.save(profile);
        DriverProfile effectiveProfile = savedProfile != null ? savedProfile : profile;

        String newState = effectiveProfile.getVerificationStatus().name() + "/" + driverUser.getStatus().name();
        adminActivityService.recordAction(
                admin,
                AdminActionType.DRIVER_APPROVED,
                "DRIVER_PROFILE",
                effectiveProfile.getId(),
                driverUser.getId(),
                previousState,
                newState,
                remarks
        );

        return buildDriverDetailResponse(effectiveProfile, vehicle);
    }

    @Transactional
    public AdminDriverDetailResponse rejectDriver(
            String adminEmail,
            Long driverProfileId,
            String reason
    ) {
        User admin = adminIdentityResolver.resolveActiveAdmin(adminEmail);
        String validatedReason = adminIdentityResolver.validateMandatoryReason(reason, "Driver rejection");
        DriverProfile profile = findDriverProfileById(driverProfileId);

        String previousState = profile.getVerificationStatus().name();
        profile.reject(validatedReason);
        profile.setReviewedByAdminId(admin.getId());

        DriverProfile savedProfile = driverProfileRepository.save(profile);
        DriverProfile effectiveProfile = savedProfile != null ? savedProfile : profile;

        adminActivityService.recordAction(
                admin,
                AdminActionType.DRIVER_REJECTED,
                "DRIVER_PROFILE",
                effectiveProfile.getId(),
                effectiveProfile.getUser().getId(),
                previousState,
                effectiveProfile.getVerificationStatus().name(),
                validatedReason
        );

        return buildDriverDetailResponse(effectiveProfile, findVehicleForProfile(effectiveProfile));
    }

    @Transactional
    public AdminDriverDetailResponse suspendDriver(
            String adminEmail,
            Long driverProfileId,
            String reason
    ) {
        User admin = adminIdentityResolver.resolveActiveAdmin(adminEmail);
        String validatedReason = adminIdentityResolver.validateMandatoryReason(reason, "Driver suspension");
        DriverProfile profile = findDriverProfileById(driverProfileId);

        if (profile.getVerificationStatus() == DriverVerificationStatus.SUSPENDED) {
            throw new InvalidRequestException("Driver verification status is already SUSPENDED.");
        }

        String previousState = profile.getVerificationStatus().name();
        profile.suspend(validatedReason);
        profile.setReviewedByAdminId(admin.getId());

        DriverProfile savedProfile = driverProfileRepository.save(profile);
        DriverProfile effectiveProfile = savedProfile != null ? savedProfile : profile;

        adminActivityService.recordAction(
                admin,
                AdminActionType.DRIVER_SUSPENDED,
                "DRIVER_PROFILE",
                effectiveProfile.getId(),
                effectiveProfile.getUser().getId(),
                previousState,
                effectiveProfile.getVerificationStatus().name(),
                validatedReason
        );

        return buildDriverDetailResponse(effectiveProfile, findVehicleForProfile(effectiveProfile));
    }

    private PagedResponse<AdminDriverSummaryResponse> queryDriverSummaries(
            Collection<DriverVerificationStatus> statuses,
            UserStatus accountStatus,
            Boolean available,
            String search,
            int page,
            int size
    ) {
        AdminIdentityResolver.SearchCriteria criteria = adminIdentityResolver.parseSearch(search);
        Pageable pageable = adminIdentityResolver.buildPageable(
                page,
                size,
                Sort.by(Sort.Direction.DESC, "createdAt", "id")
        );

        Page<DriverProfile> driverPage = driverProfileRepository.findAllFiltered(
                statuses,
                accountStatus,
                available,
                criteria.hasSearch(),
                criteria.searchPattern(),
                pageable
        );

        List<Long> driverProfileIds = driverPage.getContent().stream()
                .map(DriverProfile::getId)
                .filter(Objects::nonNull)
                .toList();

        Map<Long, Vehicle> vehiclesByDriverId = driverProfileIds.isEmpty()
                ? Map.of()
                : vehicleRepository.findAllByDriverProfileIdIn(driverProfileIds).stream()
                        .collect(Collectors.toMap(
                                vehicle -> vehicle.getDriverProfile().getId(),
                                Function.identity(),
                                (first, second) -> first
                        ));

        LocalDate today = LocalDate.now();
        return PagedResponse.from(driverPage, profile -> {
            Vehicle vehicle = profile.getId() != null ? vehiclesByDriverId.get(profile.getId()) : null;
            return toSummaryResponse(profile, vehicle, today);
        });
    }

    private AdminDriverSummaryResponse toSummaryResponse(
            DriverProfile profile,
            Vehicle vehicle,
            LocalDate referenceDate
    ) {
        User driverUser = profile.getUser();
        DriverVerificationStatusResponse verification =
                driverVerificationService.evaluateVerification(driverUser, profile, vehicle, referenceDate);

        boolean hasExpiredVehicleDocs = vehicle != null && !vehicle.getExpiredDocuments(referenceDate).isEmpty();
        String vehicleModelSummary = vehicle != null
                ? vehicle.getManufacturer() + " " + vehicle.getModel()
                : null;

        return new AdminDriverSummaryResponse(
                driverUser.getId(),
                profile.getId(),
                driverUser.getFullName(),
                driverUser.getEmail(),
                driverUser.getPhoneNumber(),
                driverUser.getStatus(),
                profile.getVerificationStatus(),
                profile.isAvailable(),
                verification.eligibleForDispatch(),
                verification.canAcceptRides(),
                profile.getLicenseNumber(),
                profile.getLicenseExpiryDate(),
                verification.licenseExpired(),
                profile.getMaskedPanNumber(),
                vehicle != null,
                vehicle != null ? vehicle.getRegistrationNumber() : null,
                vehicleModelSummary,
                hasExpiredVehicleDocs,
                profile.getAverageRating(),
                profile.getCompletedRidesCount(),
                profile.getVerificationRemarks(),
                profile.getVerifiedAt(),
                profile.getReviewedByAdminId(),
                profile.getCreatedAt(),
                profile.getUpdatedAt()
        );
    }

    private AdminDriverDetailResponse buildDriverDetailResponse(DriverProfile profile, Vehicle vehicle) {
        User driverUser = profile.getUser();
        LocalDate today = LocalDate.now();
        DriverVerificationStatusResponse verification =
                driverVerificationService.evaluateVerification(driverUser, profile, vehicle, today);
        DriverLicenseResponse license = DriverLicenseResponse.from(profile, today);
        VehicleResponse vehicleResponse = vehicle != null ? VehicleResponse.from(vehicle, today) : null;

        return new AdminDriverDetailResponse(
                driverUser.getId(),
                profile.getId(),
                driverUser.getFullName(),
                driverUser.getEmail(),
                driverUser.getPhoneNumber(),
                driverUser.getRole(),
                driverUser.getStatus(),
                profile.getDateOfBirth(),
                profile.getResidentialAddress(),
                profile.getEmergencyContactName(),
                profile.getEmergencyContactPhone(),
                profile.getMaskedPanNumber(),
                profile.getAverageRating(),
                profile.getCompletedRidesCount(),
                profile.getReviewedByAdminId(),
                verification,
                license,
                vehicleResponse,
                profile.getCreatedAt(),
                profile.getUpdatedAt()
        );
    }

    private DriverProfile findDriverProfileById(Long driverProfileId) {
        if (driverProfileId == null) {
            throw new InvalidRequestException("Driver profile ID is required.");
        }
        return driverProfileRepository.findByIdWithUser(driverProfileId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Driver profile not found with ID: " + driverProfileId
                ));
    }

    private Vehicle findVehicleForProfile(DriverProfile profile) {
        return profile.getId() != null
                ? vehicleRepository.findByDriverProfileId(profile.getId()).orElse(null)
                : null;
    }
}
