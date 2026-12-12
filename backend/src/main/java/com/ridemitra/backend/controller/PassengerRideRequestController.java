package com.ridemitra.backend.controller;

import com.ridemitra.backend.dto.CancelBookingRequest;
import com.ridemitra.backend.dto.CreateRideRequestPayload;
import com.ridemitra.backend.dto.InitiateRideRequestPaymentPayload;
import com.ridemitra.backend.dto.PagedResponse;
import com.ridemitra.backend.dto.PaymentResponse;
import com.ridemitra.backend.dto.RefundResponse;
import com.ridemitra.backend.dto.RideRequestCancellationResponse;
import com.ridemitra.backend.dto.RideRequestResponse;
import com.ridemitra.backend.entity.enums.RideRequestStatus;
import com.ridemitra.backend.security.AuthenticatedPrincipalResolver;
import com.ridemitra.backend.service.PaymentService;
import com.ridemitra.backend.service.RideRequestService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.HttpStatus;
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
 * Authenticated passenger controller for Path 2 on-demand ride requests when
 * no scheduled matching driver ride is currently available.
 */
@RestController
@RequestMapping("/api/passenger/ride-requests")
@PreAuthorize("hasRole('PASSENGER')")
@Validated
public class PassengerRideRequestController {

    private final RideRequestService rideRequestService;
    private final PaymentService paymentService;

    public PassengerRideRequestController(
            RideRequestService rideRequestService,
            PaymentService paymentService
    ) {
        this.rideRequestService = rideRequestService;
        this.paymentService = paymentService;
    }

    @PostMapping
    public ResponseEntity<RideRequestResponse> createRideRequest(
            Authentication authentication,
            @Valid @RequestBody CreateRideRequestPayload request
    ) {
        String email = AuthenticatedPrincipalResolver.extractEmail(authentication);
        RideRequestResponse created = rideRequestService.createRideRequest(email, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping
    public ResponseEntity<PagedResponse<RideRequestResponse>> listMyRequests(
            Authentication authentication,
            @RequestParam(required = false) RideRequestStatus status,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size
    ) {
        String email = AuthenticatedPrincipalResolver.extractEmail(authentication);
        return ResponseEntity.ok(rideRequestService.listPassengerRequests(email, status, page, size));
    }

    @GetMapping("/{requestId}")
    public ResponseEntity<RideRequestResponse> getRequestDetails(
            Authentication authentication,
            @PathVariable Long requestId
    ) {
        String email = AuthenticatedPrincipalResolver.extractEmail(authentication);
        return ResponseEntity.ok(rideRequestService.getPassengerRequest(email, requestId));
    }

    @PostMapping("/{requestId}/payments/initiate")
    public ResponseEntity<PaymentResponse> initiateAdvancePayment(
            Authentication authentication,
            @PathVariable Long requestId,
            @Valid @RequestBody InitiateRideRequestPaymentPayload request
    ) {
        String email = AuthenticatedPrincipalResolver.extractEmail(authentication);
        PaymentResponse response = paymentService.initiateRideRequestAdvancePayment(
                email,
                requestId,
                request.idempotencyKey()
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PostMapping("/{requestId}/cancel")
    public ResponseEntity<RideRequestCancellationResponse> cancelRequest(
            Authentication authentication,
            @PathVariable Long requestId,
            @Valid @RequestBody CancelBookingRequest request
    ) {
        String email = AuthenticatedPrincipalResolver.extractEmail(authentication);
        return ResponseEntity.ok(rideRequestService.cancelRideRequestByPassenger(email, requestId, request.reason()));
    }

    @GetMapping("/{requestId}/refund")
    public ResponseEntity<RefundResponse> getRequestRefund(
            Authentication authentication,
            @PathVariable Long requestId
    ) {
        String email = AuthenticatedPrincipalResolver.extractEmail(authentication);
        return ResponseEntity.ok(rideRequestService.getRefundForPassengerRequest(email, requestId));
    }
}
