package com.ridemitra.backend.controller;

import com.ridemitra.backend.dto.DriverLicenseRequest;
import com.ridemitra.backend.dto.DriverLicenseResponse;
import com.ridemitra.backend.security.AuthenticatedPrincipalResolver;
import com.ridemitra.backend.service.DriverLicenseService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Authenticated REST controller for driving licence submission, viewing, and renewal updates.
 */
@RestController
@RequestMapping("/api/driver/license")
@PreAuthorize("hasRole('DRIVER')")
public class DriverLicenseController {

    private final DriverLicenseService driverLicenseService;

    public DriverLicenseController(DriverLicenseService driverLicenseService) {
        this.driverLicenseService = driverLicenseService;
    }

    @GetMapping
    public ResponseEntity<DriverLicenseResponse> getLicense(Authentication authentication) {
        String email = AuthenticatedPrincipalResolver.extractEmail(authentication);
        return ResponseEntity.ok(driverLicenseService.getLicense(email));
    }

    @PostMapping
    public ResponseEntity<DriverLicenseResponse> submitLicense(
            Authentication authentication,
            @Valid @RequestBody DriverLicenseRequest request
    ) {
        String email = AuthenticatedPrincipalResolver.extractEmail(authentication);
        return ResponseEntity.ok(driverLicenseService.submitLicense(email, request));
    }

    @PutMapping
    public ResponseEntity<DriverLicenseResponse> updateLicense(
            Authentication authentication,
            @Valid @RequestBody DriverLicenseRequest request
    ) {
        String email = AuthenticatedPrincipalResolver.extractEmail(authentication);
        return ResponseEntity.ok(driverLicenseService.updateLicense(email, request));
    }
}
