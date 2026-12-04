package com.ridemitra.backend.controller;

import com.ridemitra.backend.dto.BookingCancellationResponse;
import com.ridemitra.backend.dto.BookingResponse;
import com.ridemitra.backend.dto.CancelBookingRequest;
import com.ridemitra.backend.dto.PagedResponse;
import com.ridemitra.backend.dto.PaymentResponse;
import com.ridemitra.backend.dto.RefundResponse;
import com.ridemitra.backend.entity.enums.BookingStatus;
import com.ridemitra.backend.entity.enums.PaymentStatus;
import com.ridemitra.backend.entity.enums.RefundStatus;
import com.ridemitra.backend.security.AuthenticatedPrincipalResolver;
import com.ridemitra.backend.service.BookingService;
import com.ridemitra.backend.service.CancellationAndRefundService;
import com.ridemitra.backend.service.PaymentService;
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
 * Authenticated Admin controller for inspecting bookings, payments, refunds,
 * cancelling bookings with audit logging, and safely retrying failed refunds.
 */
@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasRole('ADMIN')")
@Validated
public class AdminBookingPaymentController {

    private final BookingService bookingService;
    private final PaymentService paymentService;
    private final CancellationAndRefundService cancellationAndRefundService;

    public AdminBookingPaymentController(
            BookingService bookingService,
            PaymentService paymentService,
            CancellationAndRefundService cancellationAndRefundService
    ) {
        this.bookingService = bookingService;
        this.paymentService = paymentService;
        this.cancellationAndRefundService = cancellationAndRefundService;
    }

    @GetMapping("/bookings")
    public ResponseEntity<PagedResponse<BookingResponse>> listBookings(
            Authentication authentication,
            @RequestParam(required = false) BookingStatus status,
            @RequestParam(required = false) Long rideId,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size
    ) {
        String email = AuthenticatedPrincipalResolver.extractEmail(authentication);
        return ResponseEntity.ok(bookingService.listAllBookingsAdmin(email, status, rideId, page, size));
    }

    @PostMapping("/bookings/{bookingId}/cancel")
    public ResponseEntity<BookingCancellationResponse> cancelBooking(
            Authentication authentication,
            @PathVariable Long bookingId,
            @Valid @RequestBody CancelBookingRequest request
    ) {
        String email = AuthenticatedPrincipalResolver.extractEmail(authentication);
        return ResponseEntity.ok(cancellationAndRefundService.cancelBookingByAdmin(email, bookingId, request));
    }

    @GetMapping("/payments")
    public ResponseEntity<PagedResponse<PaymentResponse>> listPayments(
            Authentication authentication,
            @RequestParam(required = false) PaymentStatus status,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size
    ) {
        String email = AuthenticatedPrincipalResolver.extractEmail(authentication);
        return ResponseEntity.ok(paymentService.listAllPaymentsAdmin(email, status, page, size));
    }

    @GetMapping("/refunds")
    public ResponseEntity<PagedResponse<RefundResponse>> listRefunds(
            Authentication authentication,
            @RequestParam(required = false) RefundStatus status,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size
    ) {
        String email = AuthenticatedPrincipalResolver.extractEmail(authentication);
        return ResponseEntity.ok(cancellationAndRefundService.listAllRefundsAdmin(email, status, page, size));
    }

    @PostMapping("/refunds/{refundId}/retry")
    public ResponseEntity<RefundResponse> retryFailedRefund(
            Authentication authentication,
            @PathVariable Long refundId
    ) {
        String email = AuthenticatedPrincipalResolver.extractEmail(authentication);
        return ResponseEntity.ok(cancellationAndRefundService.retryFailedRefund(email, refundId));
    }
}
