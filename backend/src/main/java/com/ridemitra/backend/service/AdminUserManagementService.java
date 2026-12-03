package com.ridemitra.backend.service;

import com.ridemitra.backend.dto.AdminPassengerResponse;
import com.ridemitra.backend.dto.AdminUserResponse;
import com.ridemitra.backend.dto.PagedResponse;
import com.ridemitra.backend.dto.PassengerIdentityVerificationRequest;
import com.ridemitra.backend.entity.DriverProfile;
import com.ridemitra.backend.entity.PassengerProfile;
import com.ridemitra.backend.entity.User;
import com.ridemitra.backend.entity.enums.AdminActionType;
import com.ridemitra.backend.entity.enums.UserRole;
import com.ridemitra.backend.entity.enums.UserStatus;
import com.ridemitra.backend.exception.InvalidRequestException;
import com.ridemitra.backend.exception.ResourceNotFoundException;
import com.ridemitra.backend.repository.DriverProfileRepository;
import com.ridemitra.backend.repository.PassengerProfileRepository;
import com.ridemitra.backend.repository.UserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Service handling administrative user lifecycle controls (activate, deactivate, block)
 * and passenger account/identity management.
 */
@Service
public class AdminUserManagementService {

    private final AdminIdentityResolver adminIdentityResolver;
    private final UserRepository userRepository;
    private final PassengerProfileRepository passengerProfileRepository;
    private final DriverProfileRepository driverProfileRepository;
    private final RefreshTokenService refreshTokenService;
    private final AdminActivityService adminActivityService;

    public AdminUserManagementService(
            AdminIdentityResolver adminIdentityResolver,
            UserRepository userRepository,
            PassengerProfileRepository passengerProfileRepository,
            DriverProfileRepository driverProfileRepository,
            RefreshTokenService refreshTokenService,
            AdminActivityService adminActivityService
    ) {
        this.adminIdentityResolver = adminIdentityResolver;
        this.userRepository = userRepository;
        this.passengerProfileRepository = passengerProfileRepository;
        this.driverProfileRepository = driverProfileRepository;
        this.refreshTokenService = refreshTokenService;
        this.adminActivityService = adminActivityService;
    }

    @Transactional(readOnly = true)
    public PagedResponse<AdminUserResponse> listUsers(
            String adminEmail,
            UserRole role,
            UserStatus status,
            String search,
            int page,
            int size
    ) {
        adminIdentityResolver.resolveActiveAdmin(adminEmail);
        AdminIdentityResolver.SearchCriteria criteria = adminIdentityResolver.parseSearch(search);
        Pageable pageable = adminIdentityResolver.buildPageable(
                page,
                size,
                Sort.by(Sort.Direction.DESC, "createdAt", "id")
        );

        Page<User> users = userRepository.findAllFiltered(
                role,
                status,
                criteria.hasSearch(),
                criteria.searchPattern(),
                pageable
        );
        return PagedResponse.from(users, AdminUserResponse::from);
    }

    @Transactional(readOnly = true)
    public PagedResponse<AdminPassengerResponse> listPassengers(
            String adminEmail,
            UserStatus accountStatus,
            Boolean identityVerified,
            String search,
            int page,
            int size
    ) {
        adminIdentityResolver.resolveActiveAdmin(adminEmail);
        AdminIdentityResolver.SearchCriteria criteria = adminIdentityResolver.parseSearch(search);
        Pageable pageable = adminIdentityResolver.buildPageable(
                page,
                size,
                Sort.by(Sort.Direction.DESC, "createdAt", "id")
        );

        Page<PassengerProfile> passengers = passengerProfileRepository.findAllFiltered(
                accountStatus,
                identityVerified,
                criteria.hasSearch(),
                criteria.searchPattern(),
                pageable
        );
        return PagedResponse.from(passengers, AdminPassengerResponse::from);
    }

    @Transactional(readOnly = true)
    public AdminPassengerResponse getPassengerDetails(String adminEmail, Long userId) {
        adminIdentityResolver.resolveActiveAdmin(adminEmail);
        PassengerProfile profile = findPassengerProfileByUserId(userId);
        return AdminPassengerResponse.from(profile);
    }

    @Transactional
    public AdminPassengerResponse updatePassengerIdentityVerification(
            String adminEmail,
            Long userId,
            PassengerIdentityVerificationRequest request
    ) {
        User admin = adminIdentityResolver.resolveActiveAdmin(adminEmail);
        PassengerProfile profile = findPassengerProfileByUserId(userId);

        boolean previousVerified = profile.isIdentityVerified();
        boolean targetVerified = Boolean.TRUE.equals(request.verified());
        if (previousVerified == targetVerified) {
            throw new InvalidRequestException(
                    "Passenger identity verification is already set to " + targetVerified + "."
            );
        }

        String normalizedRemarks = adminIdentityResolver.normalizeOptionalRemarks(request.remarks());
        profile.setIdentityVerified(targetVerified);
        PassengerProfile saved = passengerProfileRepository.save(profile);
        PassengerProfile effective = saved != null ? saved : profile;

        adminActivityService.recordAction(
                admin,
                AdminActionType.PASSENGER_IDENTITY_UPDATED,
                "PASSENGER_PROFILE",
                effective.getId(),
                effective.getUser().getId(),
                "identityVerified=" + previousVerified,
                "identityVerified=" + targetVerified,
                normalizedRemarks
        );

        return AdminPassengerResponse.from(effective);
    }

    @Transactional
    public AdminUserResponse activateUser(String adminEmail, Long targetUserId, String optionalRemarks) {
        User admin = adminIdentityResolver.resolveActiveAdmin(adminEmail);
        User targetUser = findUserById(targetUserId);

        if (targetUser.getStatus() == UserStatus.ACTIVE) {
            throw new InvalidRequestException("User account is already ACTIVE.");
        }

        String remarks = adminIdentityResolver.normalizeOptionalRemarks(optionalRemarks);
        String previousStatus = targetUser.getStatus().name();
        targetUser.setStatus(UserStatus.ACTIVE);
        User saved = userRepository.save(targetUser);
        User effective = saved != null ? saved : targetUser;

        adminActivityService.recordAction(
                admin,
                AdminActionType.USER_ACTIVATED,
                "USER",
                effective.getId(),
                effective.getId(),
                previousStatus,
                UserStatus.ACTIVE.name(),
                remarks
        );

        return AdminUserResponse.from(effective);
    }

    @Transactional
    public AdminUserResponse deactivateUser(String adminEmail, Long targetUserId, String optionalRemarks) {
        User admin = adminIdentityResolver.resolveActiveAdmin(adminEmail);
        User targetUser = findUserById(targetUserId);
        assertCanDisableUser(admin, targetUser, "deactivate");

        if (targetUser.getStatus() == UserStatus.INACTIVE) {
            throw new InvalidRequestException("User account is already INACTIVE.");
        }

        String remarks = adminIdentityResolver.normalizeOptionalRemarks(optionalRemarks);
        return disableUserAccount(admin, targetUser, UserStatus.INACTIVE, AdminActionType.USER_DEACTIVATED, remarks);
    }

    @Transactional
    public AdminUserResponse blockUser(String adminEmail, Long targetUserId, String reason) {
        User admin = adminIdentityResolver.resolveActiveAdmin(adminEmail);
        String validatedReason = adminIdentityResolver.validateMandatoryReason(reason, "Blocking a user account");
        User targetUser = findUserById(targetUserId);
        assertCanDisableUser(admin, targetUser, "block");

        if (targetUser.getStatus() == UserStatus.BLOCKED) {
            throw new InvalidRequestException("User account is already BLOCKED.");
        }

        return disableUserAccount(admin, targetUser, UserStatus.BLOCKED, AdminActionType.USER_BLOCKED, validatedReason);
    }

    private AdminUserResponse disableUserAccount(
            User admin,
            User targetUser,
            UserStatus newStatus,
            AdminActionType actionType,
            String remarks
    ) {
        String previousStatus = targetUser.getStatus().name();
        targetUser.setStatus(newStatus);
        User saved = userRepository.save(targetUser);
        User effective = saved != null ? saved : targetUser;

        // Revoke all refresh tokens immediately when blocking or deactivating an account
        refreshTokenService.revokeAllUserTokens(effective);

        // Force driver offline if the disabled account belongs to a driver
        if (effective.getRole() == UserRole.DRIVER && effective.getId() != null) {
            driverProfileRepository.findByUserId(effective.getId()).ifPresent(driverProfile -> {
                if (driverProfile.isAvailable()) {
                    driverProfile.setAvailable(false);
                    driverProfileRepository.save(driverProfile);
                }
            });
        }

        adminActivityService.recordAction(
                admin,
                actionType,
                "USER",
                effective.getId(),
                effective.getId(),
                previousStatus,
                newStatus.name(),
                remarks
        );

        return AdminUserResponse.from(effective);
    }

    private void assertCanDisableUser(User admin, User targetUser, String actionVerb) {
        if (targetUser.getId() != null && targetUser.getId().equals(admin.getId())) {
            throw new InvalidRequestException(
                    "Administrators cannot " + actionVerb + " their own account."
            );
        }
        if (targetUser.getRole() == UserRole.ADMIN
                && targetUser.getStatus() == UserStatus.ACTIVE
                && userRepository.countByRoleAndStatus(UserRole.ADMIN, UserStatus.ACTIVE) <= 1) {
            throw new InvalidRequestException(
                    "Cannot " + actionVerb + " the last active administrator account."
            );
        }
    }

    private User findUserById(Long userId) {
        if (userId == null) {
            throw new InvalidRequestException("Target user ID is required.");
        }
        return userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with ID: " + userId));
    }

    private PassengerProfile findPassengerProfileByUserId(Long userId) {
        if (userId == null) {
            throw new InvalidRequestException("Passenger user ID is required.");
        }
        return passengerProfileRepository.findByUserIdWithUser(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Passenger profile not found for user ID: " + userId));
    }
}
