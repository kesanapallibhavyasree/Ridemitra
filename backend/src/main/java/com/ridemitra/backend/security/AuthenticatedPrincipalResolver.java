package com.ridemitra.backend.security;

import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.UserDetails;

/**
 * Shared utility for extracting the authenticated principal identifier (email)
 * from Spring Security {@link Authentication}.
 */
public final class AuthenticatedPrincipalResolver {

    private AuthenticatedPrincipalResolver() {
    }

    public static String extractEmail(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new InsufficientAuthenticationException("Authentication is required to access this resource.");
        }
        Object principal = authentication.getPrincipal();
        if (principal instanceof SecurityUserDetails securityUser) {
            return securityUser.getUsername();
        }
        if (principal instanceof UserDetails userDetails) {
            return userDetails.getUsername();
        }
        String name = authentication.getName();
        if (name == null || name.isBlank() || "anonymousUser".equals(name)) {
            throw new InsufficientAuthenticationException("Authenticated principal could not be identified.");
        }
        return name;
    }
}
