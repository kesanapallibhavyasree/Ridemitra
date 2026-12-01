package com.ridemitra.backend.service;

import com.ridemitra.backend.dto.PassengerProfileResponse;
import com.ridemitra.backend.dto.UpdatePassengerProfileRequest;
import com.ridemitra.backend.entity.PassengerProfile;
import com.ridemitra.backend.entity.User;
import com.ridemitra.backend.entity.enums.UserRole;
import com.ridemitra.backend.entity.enums.UserStatus;
import com.ridemitra.backend.exception.InvalidRequestException;
import com.ridemitra.backend.exception.ResourceNotFoundException;
import com.ridemitra.backend.repository.PassengerProfileRepository;
import com.ridemitra.backend.repository.UserRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

/**
 * Application service for authenticated passenger profile retrieval and updates.
 */
@Service
public class PassengerProfileService {

    private final UserRepository userRepository;
    private final PassengerProfileRepository passengerProfileRepository;

    public PassengerProfileService(
            UserRepository userRepository,
            PassengerProfileRepository passengerProfileRepository
    ) {
        this.userRepository = userRepository;
        this.passengerProfileRepository = passengerProfileRepository;
    }

    /**
     * Retrieves the profile belonging to the currently authenticated passenger.
     */
    @Transactional(readOnly = true)
    public PassengerProfileResponse getCurrentPassengerProfile(String authenticatedEmail) {
        User user = loadAuthenticatedPassenger(authenticatedEmail);
        PassengerProfile profile = findProfileForUser(user);
        return toResponse(user, profile);
    }

    /**
     * Updates permitted profile fields for the currently authenticated passenger.
     * Security-sensitive attributes (email, password, role, status, identityVerified)
     * are never modified by this operation.
     */
    @Transactional
    public PassengerProfileResponse updateCurrentPassengerProfile(
            String authenticatedEmail,
            UpdatePassengerProfileRequest request
    ) {
        if (request == null || !hasUpdatableField(request)) {
            throw new InvalidRequestException("At least one profile field must be provided for update.");
        }

        User user = loadAuthenticatedPassenger(authenticatedEmail);
        PassengerProfile profile = findProfileForUser(user);

        boolean userModified = false;

        if (request.fullName() != null) {
            String normalizedName = trimAndValidateLength(request.fullName(), 2, 100, "Full name");
            user.setFullName(normalizedName);
            userModified = true;
        }

        if (request.phoneNumber() != null) {
            String normalizedPhone = request.phoneNumber().trim();
            if (!normalizedPhone.equals(user.getPhoneNumber()) && userRepository.existsByPhoneNumber(normalizedPhone)) {
                throw new InvalidRequestException("Phone number is already in use.");
            }
            user.setPhoneNumber(normalizedPhone);
            userModified = true;
        }

        if (request.preferredAirportCode() != null) {
            profile.setPreferredAirportCode(request.preferredAirportCode().trim().toUpperCase(Locale.ROOT));
        }

        if (request.emergencyContactName() != null) {
            String normalizedContactName = trimAndValidateLength(
                    request.emergencyContactName(),
                    2,
                    100,
                    "Emergency contact name"
            );
            profile.setEmergencyContactName(normalizedContactName);
        }

        if (request.emergencyContactPhone() != null) {
            profile.setEmergencyContactPhone(request.emergencyContactPhone().trim());
        }

        User savedUser = user;
        if (userModified) {
            User persistedUser = userRepository.save(user);
            if (persistedUser != null) {
                savedUser = persistedUser;
            }
        }

        PassengerProfile persistedProfile = passengerProfileRepository.save(profile);
        PassengerProfile savedProfile = persistedProfile != null ? persistedProfile : profile;

        return toResponse(savedUser, savedProfile);
    }

    private User loadAuthenticatedPassenger(String authenticatedEmail) {
        if (authenticatedEmail == null || authenticatedEmail.isBlank()) {
            throw new InvalidRequestException("Authenticated passenger email is required.");
        }

        String normalizedEmail = authenticatedEmail.trim().toLowerCase(Locale.ROOT);
        User user = userRepository.findByEmail(normalizedEmail)
                .orElseThrow(() -> new ResourceNotFoundException("Authenticated passenger user was not found."));

        if (user.getRole() != UserRole.PASSENGER) {
            throw new AccessDeniedException("Only users with the PASSENGER role can access passenger profiles.");
        }
        if (user.getStatus() == UserStatus.BLOCKED || user.getStatus() == UserStatus.INACTIVE) {
            throw new AccessDeniedException("Account status does not permit access to passenger profile.");
        }

        return user;
    }

    private PassengerProfile findProfileForUser(User user) {
        Long userId = user.getId();
        if (userId == null) {
            throw new ResourceNotFoundException("Passenger profile not found for the authenticated user.");
        }
        return passengerProfileRepository.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Passenger profile not found for the authenticated user."));
    }

    private boolean hasUpdatableField(UpdatePassengerProfileRequest request) {
        return request.fullName() != null
                || request.phoneNumber() != null
                || request.preferredAirportCode() != null
                || request.emergencyContactName() != null
                || request.emergencyContactPhone() != null;
    }

    private String trimAndValidateLength(String value, int min, int max, String fieldLabel) {
        String trimmed = value.trim();
        if (trimmed.length() < min || trimmed.length() > max) {
            throw new InvalidRequestException(
                    String.format("%s must be between %d and %d characters.", fieldLabel, min, max)
            );
        }
        return trimmed;
    }

    private PassengerProfileResponse toResponse(User user, PassengerProfile profile) {
        return new PassengerProfileResponse(
                user.getId(),
                profile.getId(),
                user.getFullName(),
                user.getEmail(),
                user.getPhoneNumber(),
                user.getRole(),
                user.getStatus(),
                profile.getPreferredAirportCode(),
                profile.getEmergencyContactName(),
                profile.getEmergencyContactPhone(),
                profile.isIdentityVerified(),
                profile.getAverageRating(),
                profile.getCompletedRidesCount(),
                profile.getCreatedAt(),
                profile.getUpdatedAt()
        );
    }
}
