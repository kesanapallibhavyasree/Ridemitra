package com.ridemitra.backend.controller;

import com.ridemitra.backend.dto.PagedResponse;
import com.ridemitra.backend.dto.PassengerRideSearchResponse;
import com.ridemitra.backend.entity.enums.VehicleCategory;
import com.ridemitra.backend.security.AuthenticatedPrincipalResolver;
import com.ridemitra.backend.service.PassengerRideSearchService;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Authenticated REST controller allowing passengers to search and inspect
 * eligible, available airport rides.
 */
@RestController
@RequestMapping("/api/passenger/rides")
@PreAuthorize("hasRole('PASSENGER')")
@Validated
public class PassengerRideController {

    private final PassengerRideSearchService passengerRideSearchService;

    public PassengerRideController(PassengerRideSearchService passengerRideSearchService) {
        this.passengerRideSearchService = passengerRideSearchService;
    }

    @GetMapping("/search")
    public ResponseEntity<PagedResponse<PassengerRideSearchResponse>> searchAvailableRides(
            Authentication authentication,
            @RequestParam(required = false) String airportCode,
            @RequestParam(required = false) String destination,
            @RequestParam(required = false) Instant departureFrom,
            @RequestParam(required = false) Instant departureTo,
            @RequestParam(required = false) VehicleCategory vehicleCategory,
            @RequestParam(required = false)
            @Min(value = 1, message = "Minimum seats must be at least 1.")
            @Max(value = 7, message = "Minimum seats must not exceed 7.") Integer minSeats,
            @RequestParam(required = false)
            @DecimalMin(value = "1.00", message = "Maximum fare must be at least 1.00.") BigDecimal maxFare,
            @RequestParam(defaultValue = "0") @Min(value = 0, message = "Page index must not be negative.") int page,
            @RequestParam(defaultValue = "20")
            @Min(value = 1, message = "Page size must be at least 1.")
            @Max(value = 100, message = "Page size must not exceed 100.") int size
    ) {
        String email = AuthenticatedPrincipalResolver.extractEmail(authentication);
        return ResponseEntity.ok(
                passengerRideSearchService.searchAvailableRides(
                        email,
                        airportCode,
                        destination,
                        departureFrom,
                        departureTo,
                        vehicleCategory,
                        minSeats,
                        maxFare,
                        page,
                        size
                )
        );
    }

    @GetMapping("/{rideId}")
    public ResponseEntity<PassengerRideSearchResponse> getEligibleRideDetails(
            Authentication authentication,
            @PathVariable Long rideId
    ) {
        String email = AuthenticatedPrincipalResolver.extractEmail(authentication);
        return ResponseEntity.ok(passengerRideSearchService.getEligibleRideDetails(email, rideId));
    }
}
