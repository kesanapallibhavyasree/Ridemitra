package com.ridemitra.backend.controller;

import com.ridemitra.backend.dto.RideMatchRequest;
import com.ridemitra.backend.dto.RideMatchResponse;
import com.ridemitra.backend.entity.enums.RideOptionType;
import com.ridemitra.backend.entity.enums.VehicleCategory;
import com.ridemitra.backend.security.AuthenticatedPrincipalResolver;
import com.ridemitra.backend.service.RideMatchingService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Authenticated REST controller exposing read-only passenger ride matching endpoints.
 */
@RestController
@RequestMapping("/api/passenger/matches")
@PreAuthorize("hasRole('PASSENGER')")
@Validated
public class PassengerRideMatchController {

    private final RideMatchingService rideMatchingService;

    public PassengerRideMatchController(RideMatchingService rideMatchingService) {
        this.rideMatchingService = rideMatchingService;
    }

    @PostMapping
    public ResponseEntity<RideMatchResponse> findMatches(
            Authentication authentication,
            @Valid @RequestBody RideMatchRequest request
    ) {
        String email = AuthenticatedPrincipalResolver.extractEmail(authentication);
        return ResponseEntity.ok(rideMatchingService.findMatches(email, request));
    }

    @GetMapping("/quick")
    public ResponseEntity<RideMatchResponse> findQuickMatches(
            Authentication authentication,
            @RequestParam
            @NotBlank(message = "Source airport code is required.")
            @Pattern(regexp = "^[A-Za-z0-9]{3,10}$", message = "Source airport code must be 3 to 10 alphanumeric characters.")
            String airportCode,
            @RequestParam
            @NotBlank(message = "Destination name is required.")
            @Size(min = 2, max = 150, message = "Destination name must be between 2 and 150 characters.")
            String destination,
            @RequestParam(required = false) @Size(max = 120) String locality,
            @RequestParam @NotNull(message = "Preferred departure time is required.") Instant preferredDepartureTime,
            @RequestParam(defaultValue = "1") @Min(1) @Max(7) int requestedSeats,
            @RequestParam(defaultValue = "1") @Min(0) @Max(6) int requiredLuggageBags,
            @RequestParam(defaultValue = "SHARED_POOL") RideOptionType rideOptionType,
            @RequestParam(required = false) VehicleCategory preferredVehicleCategory,
            @RequestParam(required = false) @DecimalMin("1.00") BigDecimal maxFare,
            @RequestParam(defaultValue = "true") boolean includeAlternatives
    ) {
        String email = AuthenticatedPrincipalResolver.extractEmail(authentication);
        RideMatchRequest request = new RideMatchRequest(
                airportCode,
                null,
                null,
                null,
                null,
                destination,
                locality,
                null,
                null,
                preferredDepartureTime,
                null,
                null,
                null,
                requestedSeats,
                requiredLuggageBags,
                rideOptionType,
                preferredVehicleCategory,
                false,
                maxFare,
                includeAlternatives,
                null
        );
        return ResponseEntity.ok(rideMatchingService.findMatches(email, request));
    }
}
