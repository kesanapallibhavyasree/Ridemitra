package com.ridemitra.backend.controller;

import com.ridemitra.backend.dto.AdminDashboardStatsResponse;
import com.ridemitra.backend.dto.AdminUserResponse;
import com.ridemitra.backend.security.AuthenticatedPrincipalResolver;
import com.ridemitra.backend.service.AdminDashboardService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Authenticated Admin controller exposing admin identity lookup and platform statistics.
 * Preserves GET /api/admin/dashboard in {@link ProtectedTestController}.
 */
@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasRole('ADMIN')")
public class AdminDashboardController {

    private final AdminDashboardService adminDashboardService;

    public AdminDashboardController(AdminDashboardService adminDashboardService) {
        this.adminDashboardService = adminDashboardService;
    }

    @GetMapping("/me")
    public ResponseEntity<AdminUserResponse> getCurrentAdminProfile(Authentication authentication) {
        String email = AuthenticatedPrincipalResolver.extractEmail(authentication);
        return ResponseEntity.ok(adminDashboardService.getCurrentAdminProfile(email));
    }

    @GetMapping("/dashboard/stats")
    public ResponseEntity<AdminDashboardStatsResponse> getDashboardStats(Authentication authentication) {
        String email = AuthenticatedPrincipalResolver.extractEmail(authentication);
        return ResponseEntity.ok(adminDashboardService.getDashboardStats(email));
    }
}
