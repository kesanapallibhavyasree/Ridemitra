package com.ridemitra.backend.controller;

import com.ridemitra.backend.dto.VehicleRequest;
import com.ridemitra.backend.dto.VehicleResponse;
import com.ridemitra.backend.security.AuthenticatedPrincipalResolver;
import com.ridemitra.backend.service.DriverVehicleService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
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
 * Authenticated REST controller for commercial vehicle registration, retrieval, and updates.
 */
@RestController
@RequestMapping("/api/driver/vehicle")
@PreAuthorize("hasRole('DRIVER')")
public class DriverVehicleController {

    private final DriverVehicleService driverVehicleService;

    public DriverVehicleController(DriverVehicleService driverVehicleService) {
        this.driverVehicleService = driverVehicleService;
    }

    @PostMapping
    public ResponseEntity<VehicleResponse> addVehicle(
            Authentication authentication,
            @Valid @RequestBody VehicleRequest request
    ) {
        String email = AuthenticatedPrincipalResolver.extractEmail(authentication);
        VehicleResponse response = driverVehicleService.addVehicle(email, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping
    public ResponseEntity<VehicleResponse> getVehicle(Authentication authentication) {
        String email = AuthenticatedPrincipalResolver.extractEmail(authentication);
        return ResponseEntity.ok(driverVehicleService.getVehicle(email));
    }

    @PutMapping
    public ResponseEntity<VehicleResponse> updateVehicle(
            Authentication authentication,
            @Valid @RequestBody VehicleRequest request
    ) {
        String email = AuthenticatedPrincipalResolver.extractEmail(authentication);
        return ResponseEntity.ok(driverVehicleService.updateVehicle(email, request));
    }
}
