package com.ridemitra.backend.controller;

import com.ridemitra.backend.dto.AdminApprovalRequest;
import com.ridemitra.backend.dto.AdminDriverDetailResponse;
import com.ridemitra.backend.dto.AdminDriverSummaryResponse;
import com.ridemitra.backend.dto.AdminReasonRequest;
import com.ridemitra.backend.dto.PagedResponse;
import com.ridemitra.backend.entity.enums.DriverVerificationStatus;
import com.ridemitra.backend.entity.enums.UserStatus;
import com.ridemitra.backend.security.AuthenticatedPrincipalResolver;
import com.ridemitra.backend.service.AdminDriverVerificationService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Authenticated Admin controller managing driver directory inspection and compliance verification workflow.
 */
@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasRole('ADMIN')")
@Validated
public class AdminDriverController {

    private final AdminDriverVerificationService adminDriverVerificationService;

    public AdminDriverController(AdminDriverVerificationService adminDriverVerificationService) {
        this.adminDriverVerificationService = adminDriverVerificationService;
    }

    @GetMapping("/drivers")
    public ResponseEntity<PagedResponse<AdminDriverSummaryResponse>> listDrivers(
            Authentication authentication,
            @RequestParam(required = false) DriverVerificationStatus verificationStatus,
            @RequestParam(required = false) UserStatus accountStatus,
            @RequestParam(required = false) Boolean available,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") @Min(value = 0, message = "Page index must not be negative.") int page,
            @RequestParam(defaultValue = "20")
            @Min(value = 1, message = "Page size must be at least 1.")
            @Max(value = 100, message = "Page size must not exceed 100.") int size
    ) {
        String email = AuthenticatedPrincipalResolver.extractEmail(authentication);
        return ResponseEntity.ok(
                adminDriverVerificationService.listDrivers(
                        email,
                        verificationStatus,
                        accountStatus,
                        available,
                        search,
                        page,
                        size
                )
        );
    }

    @GetMapping("/drivers/{userId}")
    public ResponseEntity<AdminDriverDetailResponse> getDriverDetails(
            Authentication authentication,
            @PathVariable Long userId
    ) {
        String email = AuthenticatedPrincipalResolver.extractEmail(authentication);
        return ResponseEntity.ok(adminDriverVerificationService.getDriverDetailsByUserId(email, userId));
    }

    @GetMapping("/driver-verifications")
    public ResponseEntity<PagedResponse<AdminDriverSummaryResponse>> listVerificationApplications(
            Authentication authentication,
            @RequestParam(required = false) DriverVerificationStatus verificationStatus,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") @Min(value = 0, message = "Page index must not be negative.") int page,
            @RequestParam(defaultValue = "20")
            @Min(value = 1, message = "Page size must be at least 1.")
            @Max(value = 100, message = "Page size must not exceed 100.") int size
    ) {
        String email = AuthenticatedPrincipalResolver.extractEmail(authentication);
        return ResponseEntity.ok(
                adminDriverVerificationService.listVerificationApplications(
                        email,
                        verificationStatus,
                        search,
                        page,
                        size
                )
        );
    }

    @PostMapping("/driver-verifications/{driverProfileId}/approve")
    public ResponseEntity<AdminDriverDetailResponse> approveDriver(
            Authentication authentication,
            @PathVariable Long driverProfileId,
            @Valid @RequestBody(required = false) AdminApprovalRequest request
    ) {
        String email = AuthenticatedPrincipalResolver.extractEmail(authentication);
        String remarks = request != null ? request.remarks() : null;
        return ResponseEntity.ok(
                adminDriverVerificationService.approveDriver(email, driverProfileId, remarks)
        );
    }

    @PostMapping("/driver-verifications/{driverProfileId}/reject")
    public ResponseEntity<AdminDriverDetailResponse> rejectDriver(
            Authentication authentication,
            @PathVariable Long driverProfileId,
            @Valid @RequestBody AdminReasonRequest request
    ) {
        String email = AuthenticatedPrincipalResolver.extractEmail(authentication);
        return ResponseEntity.ok(
                adminDriverVerificationService.rejectDriver(email, driverProfileId, request.reason())
        );
    }

    @PostMapping("/driver-verifications/{driverProfileId}/suspend")
    public ResponseEntity<AdminDriverDetailResponse> suspendDriver(
            Authentication authentication,
            @PathVariable Long driverProfileId,
            @Valid @RequestBody AdminReasonRequest request
    ) {
        String email = AuthenticatedPrincipalResolver.extractEmail(authentication);
        return ResponseEntity.ok(
                adminDriverVerificationService.suspendDriver(email, driverProfileId, request.reason())
        );
    }
}
