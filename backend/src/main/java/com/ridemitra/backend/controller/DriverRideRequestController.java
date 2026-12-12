package com.ridemitra.backend.controller;

import com.ridemitra.backend.dto.DriverAvailableRequestResponse;
import com.ridemitra.backend.dto.DriverBookingSummaryResponse;
import com.ridemitra.backend.dto.RejectRideRequestPayload;
import com.ridemitra.backend.security.AuthenticatedPrincipalResolver;
import com.ridemitra.backend.service.RideRequestService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * Authenticated driver controller for viewing ranked Path 2 passenger ride requests
 * and accepting or declining dispatches under transactional single-driver locking.
 */
@RestController
@RequestMapping("/api/driver/ride-requests")
@PreAuthorize("hasRole('DRIVER')")
public class DriverRideRequestController {

    private final RideRequestService rideRequestService;

    public DriverRideRequestController(RideRequestService rideRequestService) {
        this.rideRequestService = rideRequestService;
    }

    @GetMapping
    public ResponseEntity<List<DriverAvailableRequestResponse>> listAvailableRequests(Authentication authentication) {
        String email = AuthenticatedPrincipalResolver.extractEmail(authentication);
        return ResponseEntity.ok(rideRequestService.listAvailableRequestsForDriver(email));
    }

    @PostMapping("/{requestId}/accept")
    public ResponseEntity<DriverBookingSummaryResponse> acceptRequest(
            Authentication authentication,
            @PathVariable Long requestId
    ) {
        String email = AuthenticatedPrincipalResolver.extractEmail(authentication);
        return ResponseEntity.ok(rideRequestService.acceptRideRequest(email, requestId));
    }

    @PostMapping("/{requestId}/reject")
    public ResponseEntity<Map<String, String>> rejectRequest(
            Authentication authentication,
            @PathVariable Long requestId,
            @Valid @RequestBody(required = false) RejectRideRequestPayload payload
    ) {
        String email = AuthenticatedPrincipalResolver.extractEmail(authentication);
        String reason = payload != null ? payload.reason() : null;
        rideRequestService.rejectRideRequest(email, requestId, reason);
        return ResponseEntity.ok(Map.of("message", "Ride request declined."));
    }
}
