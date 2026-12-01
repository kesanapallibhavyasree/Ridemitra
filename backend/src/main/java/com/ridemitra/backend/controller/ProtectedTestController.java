package com.ridemitra.backend.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * Controller providing test endpoints to verify Passenger, Driver, and Admin role enforcement.
 */
@RestController
@RequestMapping("/api")
public class ProtectedTestController {

    @GetMapping("/passenger/dashboard")
    @PreAuthorize("hasRole('PASSENGER')")
    public ResponseEntity<Map<String, String>> passengerAccess() {
        return ResponseEntity.ok(Map.of("access", "GRANTED_PASSENGER"));
    }

    @GetMapping("/driver/dashboard")
    @PreAuthorize("hasRole('DRIVER')")
    public ResponseEntity<Map<String, String>> driverAccess() {
        return ResponseEntity.ok(Map.of("access", "GRANTED_DRIVER"));
    }

    @GetMapping("/admin/dashboard")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Map<String, String>> adminAccess() {
        return ResponseEntity.ok(Map.of("access", "GRANTED_ADMIN"));
    }
}
