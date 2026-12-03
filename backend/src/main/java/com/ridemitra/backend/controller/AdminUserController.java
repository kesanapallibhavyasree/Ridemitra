package com.ridemitra.backend.controller;

import com.ridemitra.backend.dto.AdminApprovalRequest;
import com.ridemitra.backend.dto.AdminPassengerResponse;
import com.ridemitra.backend.dto.AdminReasonRequest;
import com.ridemitra.backend.dto.AdminUserResponse;
import com.ridemitra.backend.dto.PagedResponse;
import com.ridemitra.backend.dto.PassengerIdentityVerificationRequest;
import com.ridemitra.backend.entity.enums.UserRole;
import com.ridemitra.backend.entity.enums.UserStatus;
import com.ridemitra.backend.security.AuthenticatedPrincipalResolver;
import com.ridemitra.backend.service.AdminUserManagementService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Authenticated Admin controller managing platform user account lifecycle
 * and passenger account/identity verification.
 */
@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasRole('ADMIN')")
@Validated
public class AdminUserController {

    private final AdminUserManagementService adminUserManagementService;

    public AdminUserController(AdminUserManagementService adminUserManagementService) {
        this.adminUserManagementService = adminUserManagementService;
    }

    @GetMapping("/users")
    public ResponseEntity<PagedResponse<AdminUserResponse>> listUsers(
            Authentication authentication,
            @RequestParam(required = false) UserRole role,
            @RequestParam(required = false) UserStatus status,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") @Min(value = 0, message = "Page index must not be negative.") int page,
            @RequestParam(defaultValue = "20")
            @Min(value = 1, message = "Page size must be at least 1.")
            @Max(value = 100, message = "Page size must not exceed 100.") int size
    ) {
        String email = AuthenticatedPrincipalResolver.extractEmail(authentication);
        return ResponseEntity.ok(adminUserManagementService.listUsers(email, role, status, search, page, size));
    }

    @PatchMapping("/users/{userId}/activate")
    public ResponseEntity<AdminUserResponse> activateUser(
            Authentication authentication,
            @PathVariable Long userId,
            @Valid @RequestBody(required = false) AdminApprovalRequest request
    ) {
        String email = AuthenticatedPrincipalResolver.extractEmail(authentication);
        String remarks = request != null ? request.remarks() : null;
        return ResponseEntity.ok(adminUserManagementService.activateUser(email, userId, remarks));
    }

    @PatchMapping("/users/{userId}/deactivate")
    public ResponseEntity<AdminUserResponse> deactivateUser(
            Authentication authentication,
            @PathVariable Long userId,
            @Valid @RequestBody(required = false) AdminApprovalRequest request
    ) {
        String email = AuthenticatedPrincipalResolver.extractEmail(authentication);
        String remarks = request != null ? request.remarks() : null;
        return ResponseEntity.ok(adminUserManagementService.deactivateUser(email, userId, remarks));
    }

    @PatchMapping("/users/{userId}/block")
    public ResponseEntity<AdminUserResponse> blockUser(
            Authentication authentication,
            @PathVariable Long userId,
            @Valid @RequestBody AdminReasonRequest request
    ) {
        String email = AuthenticatedPrincipalResolver.extractEmail(authentication);
        return ResponseEntity.ok(adminUserManagementService.blockUser(email, userId, request.reason()));
    }

    @GetMapping("/passengers")
    public ResponseEntity<PagedResponse<AdminPassengerResponse>> listPassengers(
            Authentication authentication,
            @RequestParam(required = false) UserStatus status,
            @RequestParam(required = false) Boolean identityVerified,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") @Min(value = 0, message = "Page index must not be negative.") int page,
            @RequestParam(defaultValue = "20")
            @Min(value = 1, message = "Page size must be at least 1.")
            @Max(value = 100, message = "Page size must not exceed 100.") int size
    ) {
        String email = AuthenticatedPrincipalResolver.extractEmail(authentication);
        return ResponseEntity.ok(
                adminUserManagementService.listPassengers(email, status, identityVerified, search, page, size)
        );
    }

    @GetMapping("/passengers/{userId}")
    public ResponseEntity<AdminPassengerResponse> getPassengerDetails(
            Authentication authentication,
            @PathVariable Long userId
    ) {
        String email = AuthenticatedPrincipalResolver.extractEmail(authentication);
        return ResponseEntity.ok(adminUserManagementService.getPassengerDetails(email, userId));
    }

    @PatchMapping("/passengers/{userId}/identity-verification")
    public ResponseEntity<AdminPassengerResponse> updatePassengerIdentityVerification(
            Authentication authentication,
            @PathVariable Long userId,
            @Valid @RequestBody PassengerIdentityVerificationRequest request
    ) {
        String email = AuthenticatedPrincipalResolver.extractEmail(authentication);
        return ResponseEntity.ok(
                adminUserManagementService.updatePassengerIdentityVerification(email, userId, request)
        );
    }
}
