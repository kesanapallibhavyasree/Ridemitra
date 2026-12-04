package com.ridemitra.backend.controller;

import com.ridemitra.backend.dto.CancelRideRequest;
import com.ridemitra.backend.dto.CreateRideRequest;
import com.ridemitra.backend.dto.DriverRideResponse;
import com.ridemitra.backend.dto.PagedResponse;
import com.ridemitra.backend.dto.UpdateRideRequest;
import com.ridemitra.backend.dto.UpdateRideSeatsRequest;
import com.ridemitra.backend.dto.UpdateRideStatusRequest;
import com.ridemitra.backend.entity.enums.RideStatus;
import com.ridemitra.backend.security.AuthenticatedPrincipalResolver;
import com.ridemitra.backend.service.DriverRideService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;

/**
 * Authenticated REST controller for eligible drivers to create, view, update,
 * manage seat counts, transition status, and cancel their airport rides.
 */
@RestController
@RequestMapping("/api/driver/rides")
@PreAuthorize("hasRole('DRIVER')")
@Validated
public class DriverRideController {

    private final DriverRideService driverRideService;

    public DriverRideController(DriverRideService driverRideService) {
        this.driverRideService = driverRideService;
    }

    @PostMapping
    public ResponseEntity<DriverRideResponse> createRide(
            Authentication authentication,
            @Valid @RequestBody CreateRideRequest request
    ) {
        String email = AuthenticatedPrincipalResolver.extractEmail(authentication);
        DriverRideResponse response = driverRideService.createRide(email, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping
    public ResponseEntity<PagedResponse<DriverRideResponse>> listMyRides(
            Authentication authentication,
            @RequestParam(required = false) RideStatus status,
            @RequestParam(required = false) Instant fromTime,
            @RequestParam(required = false) Instant toTime,
            @RequestParam(defaultValue = "0") @Min(value = 0, message = "Page index must not be negative.") int page,
            @RequestParam(defaultValue = "20")
            @Min(value = 1, message = "Page size must be at least 1.")
            @Max(value = 100, message = "Page size must not exceed 100.") int size
    ) {
        String email = AuthenticatedPrincipalResolver.extractEmail(authentication);
        return ResponseEntity.ok(driverRideService.listMyRides(email, status, fromTime, toTime, page, size));
    }

    @GetMapping("/{rideId}")
    public ResponseEntity<DriverRideResponse> getMyRide(
            Authentication authentication,
            @PathVariable Long rideId
    ) {
        String email = AuthenticatedPrincipalResolver.extractEmail(authentication);
        return ResponseEntity.ok(driverRideService.getMyRide(email, rideId));
    }

    @PutMapping("/{rideId}")
    public ResponseEntity<DriverRideResponse> updateMyRide(
            Authentication authentication,
            @PathVariable Long rideId,
            @Valid @RequestBody UpdateRideRequest request
    ) {
        String email = AuthenticatedPrincipalResolver.extractEmail(authentication);
        return ResponseEntity.ok(driverRideService.updateMyRide(email, rideId, request));
    }

    @PatchMapping("/{rideId}/seats")
    public ResponseEntity<DriverRideResponse> updateRideSeats(
            Authentication authentication,
            @PathVariable Long rideId,
            @Valid @RequestBody UpdateRideSeatsRequest request
    ) {
        String email = AuthenticatedPrincipalResolver.extractEmail(authentication);
        return ResponseEntity.ok(driverRideService.updateRideSeats(email, rideId, request));
    }

    @PatchMapping("/{rideId}/status")
    public ResponseEntity<DriverRideResponse> updateRideStatus(
            Authentication authentication,
            @PathVariable Long rideId,
            @Valid @RequestBody UpdateRideStatusRequest request
    ) {
        String email = AuthenticatedPrincipalResolver.extractEmail(authentication);
        return ResponseEntity.ok(driverRideService.updateRideStatus(email, rideId, request));
    }

    @PostMapping("/{rideId}/cancel")
    public ResponseEntity<DriverRideResponse> cancelRide(
            Authentication authentication,
            @PathVariable Long rideId,
            @Valid @RequestBody CancelRideRequest request
    ) {
        String email = AuthenticatedPrincipalResolver.extractEmail(authentication);
        return ResponseEntity.ok(driverRideService.cancelRide(email, rideId, request));
    }
}
