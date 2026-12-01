package com.ridemitra.backend.controller;

import com.ridemitra.backend.dto.DriverVerificationStatusResponse;
import com.ridemitra.backend.security.AuthenticatedPrincipalResolver;
import com.ridemitra.backend.service.DriverVerificationService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Authenticated REST controller exposing driver verification status and
 * authoritative ride-acceptance eligibility verification.
 */
@RestController
@RequestMapping("/api/driver/verification")
@PreAuthorize("hasRole('DRIVER')")
public class DriverVerificationController {

    private final DriverVerificationService driverVerificationService;

    public DriverVerificationController(DriverVerificationService driverVerificationService) {
        this.driverVerificationService = driverVerificationService;
    }

    @GetMapping
    public ResponseEntity<DriverVerificationStatusResponse> getVerificationStatus(Authentication authentication) {
        String email = AuthenticatedPrincipalResolver.extractEmail(authentication);
        return ResponseEntity.ok(driverVerificationService.getVerificationStatus(email));
    }

    @GetMapping("/eligibility")
    public ResponseEntity<DriverVerificationStatusResponse> verifyRideEligibility(Authentication authentication) {
        String email = AuthenticatedPrincipalResolver.extractEmail(authentication);
        return ResponseEntity.ok(driverVerificationService.assertDriverEligibleForRides(email));
    }
}
