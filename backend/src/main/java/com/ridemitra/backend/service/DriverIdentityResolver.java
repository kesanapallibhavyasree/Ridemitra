package com.ridemitra.backend.service;

import com.ridemitra.backend.entity.DriverProfile;
import com.ridemitra.backend.entity.User;
import com.ridemitra.backend.entity.enums.UserRole;
import com.ridemitra.backend.entity.enums.UserStatus;
import com.ridemitra.backend.exception.InvalidRequestException;
import com.ridemitra.backend.exception.ResourceNotFoundException;
import com.ridemitra.backend.repository.DriverProfileRepository;
import com.ridemitra.backend.repository.UserRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

import java.util.Locale;

/**
 * Shared resolver loading the authenticated {@link User} and {@link DriverProfile}
 * strictly from the authenticated JWT principal email and validating driver ownership/status.
 */
@Service
public class DriverIdentityResolver {

    private final UserRepository userRepository;
    private final DriverProfileRepository driverProfileRepository;

    public DriverIdentityResolver(
            UserRepository userRepository,
            DriverProfileRepository driverProfileRepository
    ) {
        this.userRepository = userRepository;
        this.driverProfileRepository = driverProfileRepository;
    }

    public DriverAccountContext resolveAuthenticatedDriver(String authenticatedEmail) {
        if (authenticatedEmail == null || authenticatedEmail.isBlank()) {
            throw new InvalidRequestException("Authenticated driver email is required.");
        }

        String normalizedEmail = authenticatedEmail.trim().toLowerCase(Locale.ROOT);
        User user = userRepository.findByEmail(normalizedEmail)
                .orElseThrow(() -> new ResourceNotFoundException("Authenticated driver user was not found."));

        if (user.getRole() != UserRole.DRIVER) {
            throw new AccessDeniedException("Only users with the DRIVER role can access driver resources.");
        }
        if (user.getStatus() == UserStatus.BLOCKED || user.getStatus() == UserStatus.INACTIVE) {
            throw new AccessDeniedException("Account status does not permit access to driver resources.");
        }

        Long userId = user.getId();
        if (userId == null) {
            throw new ResourceNotFoundException("Driver profile not found for the authenticated user.");
        }
        DriverProfile profile = driverProfileRepository.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Driver profile not found for the authenticated user."));

        return new DriverAccountContext(user, profile);
    }

    public String trimAndValidateLength(String value, int min, int max, String fieldLabel) {
        String trimmed = value.trim();
        if (trimmed.length() < min || trimmed.length() > max) {
            throw new InvalidRequestException(
                    String.format("%s must be between %d and %d characters.", fieldLabel, min, max)
            );
        }
        return trimmed;
    }

    public String normalizeOptionalUrl(String url) {
        return (url == null || url.isBlank()) ? null : url.trim();
    }

    public record DriverAccountContext(User user, DriverProfile profile) {
    }
}
