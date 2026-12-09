package com.ridemitra.backend.controller;

import com.ridemitra.backend.dto.DriverBookingSummaryResponse;
import com.ridemitra.backend.dto.PagedResponse;
import com.ridemitra.backend.entity.enums.BookingStatus;
import com.ridemitra.backend.security.AuthenticatedPrincipalResolver;
import com.ridemitra.backend.service.BookingService;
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

/**
 * Authenticated REST controller allowing drivers to inspect sanitized passenger booking
 * summaries across all rides they own or for a specific ride.
 */
@RestController
@RequestMapping("/api/driver")
@PreAuthorize("hasRole('DRIVER')")
@Validated
public class DriverBookingController {

    private final BookingService bookingService;

    public DriverBookingController(BookingService bookingService) {
        this.bookingService = bookingService;
    }

    @GetMapping("/bookings")
    public ResponseEntity<PagedResponse<DriverBookingSummaryResponse>> listAllDriverBookings(
            Authentication authentication,
            @RequestParam(required = false) BookingStatus status,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size
    ) {
        String email = AuthenticatedPrincipalResolver.extractEmail(authentication);
        return ResponseEntity.ok(bookingService.listAllDriverBookings(email, status, page, size));
    }

    @GetMapping("/rides/{rideId}/bookings")
    public ResponseEntity<PagedResponse<DriverBookingSummaryResponse>> listRideBookings(
            Authentication authentication,
            @PathVariable Long rideId,
            @RequestParam(required = false) BookingStatus status,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size
    ) {
        String email = AuthenticatedPrincipalResolver.extractEmail(authentication);
        return ResponseEntity.ok(bookingService.listDriverRideBookings(email, rideId, status, page, size));
    }
}
