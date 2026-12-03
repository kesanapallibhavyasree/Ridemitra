package com.ridemitra.backend.service;

import com.ridemitra.backend.entity.User;
import com.ridemitra.backend.entity.enums.UserRole;
import com.ridemitra.backend.entity.enums.UserStatus;
import com.ridemitra.backend.exception.InvalidRequestException;
import com.ridemitra.backend.exception.ResourceNotFoundException;
import com.ridemitra.backend.repository.UserRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

import java.util.Locale;

/**
 * Shared resolver validating the authenticated {@link User} for administrative endpoints,
 * verifying both {@code ADMIN} role and {@code ACTIVE} account status, plus shared query/reason helpers.
 */
@Service
public class AdminIdentityResolver {

    public static final int DEFAULT_PAGE = 0;
    public static final int DEFAULT_SIZE = 20;
    public static final int MAX_PAGE_SIZE = 100;
    public static final int MIN_REASON_LENGTH = 10;
    public static final int MAX_REMARKS_LENGTH = 255;

    private final UserRepository userRepository;

    public AdminIdentityResolver(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    public User resolveActiveAdmin(String authenticatedEmail) {
        if (authenticatedEmail == null || authenticatedEmail.isBlank()) {
            throw new InvalidRequestException("Authenticated admin email is required.");
        }

        String normalizedEmail = authenticatedEmail.trim().toLowerCase(Locale.ROOT);
        User adminUser = userRepository.findByEmail(normalizedEmail)
                .orElseThrow(() -> new ResourceNotFoundException("Authenticated admin account was not found."));

        if (adminUser.getRole() != UserRole.ADMIN) {
            throw new AccessDeniedException("Only users with the ADMIN role can access administrative resources.");
        }
        if (adminUser.getStatus() != UserStatus.ACTIVE) {
            throw new AccessDeniedException("Admin account must be ACTIVE to perform administrative operations.");
        }
        return adminUser;
    }

    public SearchCriteria parseSearch(String rawSearch) {
        if (rawSearch == null || rawSearch.isBlank()) {
            return new SearchCriteria(false, "");
        }
        String trimmed = rawSearch.trim();
        if (trimmed.length() > 100) {
            throw new InvalidRequestException("Search query must not exceed 100 characters.");
        }
        return new SearchCriteria(true, "%" + trimmed.toLowerCase(Locale.ROOT) + "%");
    }

    public String validateMandatoryReason(String rawReason, String actionLabel) {
        if (rawReason == null || rawReason.isBlank()) {
            throw new InvalidRequestException(actionLabel + " requires a non-blank reason.");
        }
        String trimmed = rawReason.trim();
        if (trimmed.length() < MIN_REASON_LENGTH || trimmed.length() > MAX_REMARKS_LENGTH) {
            throw new InvalidRequestException(
                    String.format(
                            "%s reason must be between %d and %d characters.",
                            actionLabel,
                            MIN_REASON_LENGTH,
                            MAX_REMARKS_LENGTH
                    )
            );
        }
        return trimmed;
    }

    public String normalizeOptionalRemarks(String rawRemarks) {
        if (rawRemarks == null || rawRemarks.isBlank()) {
            return null;
        }
        String trimmed = rawRemarks.trim();
        if (trimmed.length() > MAX_REMARKS_LENGTH) {
            throw new InvalidRequestException(
                    String.format("Verification remarks must not exceed %d characters.", MAX_REMARKS_LENGTH)
            );
        }
        return trimmed;
    }

    public Pageable buildPageable(int page, int size, Sort sort) {
        if (page < 0) {
            throw new InvalidRequestException("Page index must not be negative.");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new InvalidRequestException(
                    String.format("Page size must be between 1 and %d.", MAX_PAGE_SIZE)
            );
        }
        return PageRequest.of(page, size, sort);
    }

    public record SearchCriteria(boolean hasSearch, String searchPattern) {
    }
}
