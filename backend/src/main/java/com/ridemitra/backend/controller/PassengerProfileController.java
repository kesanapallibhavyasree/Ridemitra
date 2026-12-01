package com.ridemitra.backend.controller;

import com.ridemitra.backend.dto.PassengerProfileResponse;
import com.ridemitra.backend.dto.UpdatePassengerProfileRequest;
import com.ridemitra.backend.security.SecurityUserDetails;
import com.ridemitra.backend.service.PassengerProfileService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Authenticated REST controller for passenger profile retrieval and updates.
 */
@RestController
@RequestMapping("/api/passenger/profile")
@PreAuthorize("hasRole('PASSENGER')")
public class PassengerProfileController {

    private final PassengerProfileService passengerProfileService;

    public PassengerProfileController(PassengerProfileService passengerProfileService) {
        this.passengerProfileService = passengerProfileService;
    }

    @GetMapping
    public ResponseEntity<PassengerProfileResponse> getProfile(Authentication authentication) {
        String authenticatedEmail = extractAuthenticatedEmail(authentication);
        return ResponseEntity.ok(passengerProfileService.getCurrentPassengerProfile(authenticatedEmail));
    }

    @PutMapping
    public ResponseEntity<PassengerProfileResponse> updateProfile(
            Authentication authentication,
            @Valid @RequestBody UpdatePassengerProfileRequest request
    ) {
        String authenticatedEmail = extractAuthenticatedEmail(authentication);
        return ResponseEntity.ok(passengerProfileService.updateCurrentPassengerProfile(authenticatedEmail, request));
    }

    private String extractAuthenticatedEmail(Authentication authentication) {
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
