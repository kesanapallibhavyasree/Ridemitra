package com.ridemitra.backend.controller;

import com.ridemitra.backend.dto.DriverAvailabilityRequest;
import com.ridemitra.backend.dto.DriverProfileResponse;
import com.ridemitra.backend.dto.UpdateDriverProfileRequest;
import com.ridemitra.backend.security.AuthenticatedPrincipalResolver;
import com.ridemitra.backend.service.DriverProfileService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Authenticated REST controller for driver profile retrieval, updates, and availability control.
 */
@RestController
@RequestMapping("/api/driver")
@PreAuthorize("hasRole('DRIVER')")
public class DriverProfileController {

    private final DriverProfileService driverProfileService;

    public DriverProfileController(DriverProfileService driverProfileService) {
        this.driverProfileService = driverProfileService;
    }

    @GetMapping("/profile")
    public ResponseEntity<DriverProfileResponse> getProfile(Authentication authentication) {
        String email = AuthenticatedPrincipalResolver.extractEmail(authentication);
        return ResponseEntity.ok(driverProfileService.getCurrentDriverProfile(email));
    }

    @PutMapping("/profile")
    public ResponseEntity<DriverProfileResponse> updateProfile(
            Authentication authentication,
            @Valid @RequestBody UpdateDriverProfileRequest request
    ) {
        String email = AuthenticatedPrincipalResolver.extractEmail(authentication);
        return ResponseEntity.ok(driverProfileService.updateCurrentDriverProfile(email, request));
    }

    @PatchMapping("/availability")
    public ResponseEntity<DriverProfileResponse> updateAvailability(
            Authentication authentication,
            @Valid @RequestBody DriverAvailabilityRequest request
    ) {
        String email = AuthenticatedPrincipalResolver.extractEmail(authentication);
        return ResponseEntity.ok(driverProfileService.updateAvailability(email, request));
    }
}
