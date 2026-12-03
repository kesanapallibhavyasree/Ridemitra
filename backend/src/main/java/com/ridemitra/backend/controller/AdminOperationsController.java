package com.ridemitra.backend.controller;

import com.ridemitra.backend.dto.AdminActivityLogResponse;
import com.ridemitra.backend.dto.AdminBookingPaymentSummaryResponse;
import com.ridemitra.backend.dto.PagedResponse;
import com.ridemitra.backend.entity.enums.AdminActionType;
import com.ridemitra.backend.security.AuthenticatedPrincipalResolver;
import com.ridemitra.backend.service.AdminActivityService;
import com.ridemitra.backend.service.AdminBookingPaymentService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Authenticated Admin controller exposing module availability summaries for bookings/payments
 * and administrative activity audit logs.
 */
@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasRole('ADMIN')")
@Validated
public class AdminOperationsController {

    private final AdminBookingPaymentService adminBookingPaymentService;
    private final AdminActivityService adminActivityService;

    public AdminOperationsController(
            AdminBookingPaymentService adminBookingPaymentService,
            AdminActivityService adminActivityService
    ) {
        this.adminBookingPaymentService = adminBookingPaymentService;
        this.adminActivityService = adminActivityService;
    }

    @GetMapping("/bookings/summary")
    public ResponseEntity<AdminBookingPaymentSummaryResponse> getBookingsSummary(Authentication authentication) {
        String email = AuthenticatedPrincipalResolver.extractEmail(authentication);
        return ResponseEntity.ok(adminBookingPaymentService.getBookingsSummary(email));
    }

    @GetMapping("/payments/summary")
    public ResponseEntity<AdminBookingPaymentSummaryResponse> getPaymentsSummary(Authentication authentication) {
        String email = AuthenticatedPrincipalResolver.extractEmail(authentication);
        return ResponseEntity.ok(adminBookingPaymentService.getPaymentsSummary(email));
    }

    @GetMapping("/activities")
    public ResponseEntity<PagedResponse<AdminActivityLogResponse>> getActivities(
            Authentication authentication,
            @RequestParam(required = false) AdminActionType action,
            @RequestParam(required = false) Long adminUserId,
            @RequestParam(required = false) Long targetUserId,
            @RequestParam(defaultValue = "0") @Min(value = 0, message = "Page index must not be negative.") int page,
            @RequestParam(defaultValue = "20")
            @Min(value = 1, message = "Page size must be at least 1.")
            @Max(value = 100, message = "Page size must not exceed 100.") int size
    ) {
        String email = AuthenticatedPrincipalResolver.extractEmail(authentication);
        return ResponseEntity.ok(
                adminActivityService.getActivities(email, action, adminUserId, targetUserId, page, size)
        );
    }
}
