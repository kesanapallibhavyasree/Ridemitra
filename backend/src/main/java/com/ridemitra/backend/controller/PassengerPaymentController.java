package com.ridemitra.backend.controller;

import com.ridemitra.backend.dto.InitiatePaymentRequest;
import com.ridemitra.backend.dto.PaymentResponse;
import com.ridemitra.backend.dto.VerifyPaymentRequest;
import com.ridemitra.backend.security.AuthenticatedPrincipalResolver;
import com.ridemitra.backend.service.PaymentService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Authenticated REST controller for passenger payment initiation and HMAC verification.
 */
@RestController
@RequestMapping("/api/passenger/payments")
@PreAuthorize("hasRole('PASSENGER')")
public class PassengerPaymentController {

    private final PaymentService paymentService;

    public PassengerPaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @PostMapping("/initiate")
    public ResponseEntity<PaymentResponse> initiatePayment(
            Authentication authentication,
            @Valid @RequestBody InitiatePaymentRequest request
    ) {
        String email = AuthenticatedPrincipalResolver.extractEmail(authentication);
        PaymentResponse response = paymentService.initiatePayment(email, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PostMapping("/verify")
    public ResponseEntity<PaymentResponse> verifyPayment(
            Authentication authentication,
            @Valid @RequestBody VerifyPaymentRequest request
    ) {
        String email = AuthenticatedPrincipalResolver.extractEmail(authentication);
        return ResponseEntity.ok(paymentService.verifyPayment(email, request));
    }
}
