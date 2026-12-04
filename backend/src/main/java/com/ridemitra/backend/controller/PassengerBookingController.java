package com.ridemitra.backend.controller;

import com.ridemitra.backend.dto.BookingCancellationResponse;
import com.ridemitra.backend.dto.BookingResponse;
import com.ridemitra.backend.dto.CancelBookingRequest;
import com.ridemitra.backend.dto.CreateBookingRequest;
import com.ridemitra.backend.dto.PagedResponse;
import com.ridemitra.backend.dto.PaymentResponse;
import com.ridemitra.backend.dto.RefundResponse;
import com.ridemitra.backend.entity.enums.BookingStatus;
import com.ridemitra.backend.security.AuthenticatedPrincipalResolver;
import com.ridemitra.backend.service.BookingService;
import com.ridemitra.backend.service.CancellationAndRefundService;
import com.ridemitra.backend.service.PaymentService;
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

import java.util.List;

/**
 * Authenticated REST controller for passenger booking creation, retrieval,
 * cancellation, payment lookup, and refund status inspection.
 */
@RestController
@RequestMapping("/api/passenger/bookings")
@PreAuthorize("hasRole('PASSENGER')")
@Validated
public class PassengerBookingController {

    private final BookingService bookingService;
    private final PaymentService paymentService;
    private final CancellationAndRefundService cancellationAndRefundService;

    public PassengerBookingController(
            BookingService bookingService,
            PaymentService paymentService,
            CancellationAndRefundService cancellationAndRefundService
    ) {
        this.bookingService = bookingService;
        this.paymentService = paymentService;
        this.cancellationAndRefundService = cancellationAndRefundService;
    }

    @PostMapping
    public ResponseEntity<BookingResponse> createBooking(
            Authentication authentication,
            @Valid @RequestBody CreateBookingRequest request
    ) {
        String email = AuthenticatedPrincipalResolver.extractEmail(authentication);
        BookingResponse response = bookingService.createBooking(email, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping
    public ResponseEntity<PagedResponse<BookingResponse>> listMyBookings(
            Authentication authentication,
            @RequestParam(required = false) BookingStatus status,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size
    ) {
        String email = AuthenticatedPrincipalResolver.extractEmail(authentication);
        return ResponseEntity.ok(bookingService.listPassengerBookings(email, status, page, size));
    }

    @GetMapping("/{bookingId}")
    public ResponseEntity<BookingResponse> getMyBooking(
            Authentication authentication,
            @PathVariable Long bookingId
    ) {
        String email = AuthenticatedPrincipalResolver.extractEmail(authentication);
        return ResponseEntity.ok(bookingService.getPassengerBooking(email, bookingId));
    }

    @PostMapping("/{bookingId}/cancel")
    public ResponseEntity<BookingCancellationResponse> cancelMyBooking(
            Authentication authentication,
            @PathVariable Long bookingId,
            @Valid @RequestBody CancelBookingRequest request
    ) {
        String email = AuthenticatedPrincipalResolver.extractEmail(authentication);
        return ResponseEntity.ok(cancellationAndRefundService.cancelBookingByPassenger(email, bookingId, request));
    }

    @GetMapping("/{bookingId}/payment")
    public ResponseEntity<List<PaymentResponse>> getBookingPayments(
            Authentication authentication,
            @PathVariable Long bookingId
    ) {
        String email = AuthenticatedPrincipalResolver.extractEmail(authentication);
        return ResponseEntity.ok(paymentService.getPaymentsForPassengerBooking(email, bookingId));
    }

    @GetMapping("/{bookingId}/refund")
    public ResponseEntity<RefundResponse> getBookingRefund(
            Authentication authentication,
            @PathVariable Long bookingId
    ) {
        String email = AuthenticatedPrincipalResolver.extractEmail(authentication);
        return ResponseEntity.ok(cancellationAndRefundService.getRefundForPassengerBooking(email, bookingId));
    }
}
