package com.ridemitra.backend.dto;

import com.ridemitra.backend.entity.Booking;
import com.ridemitra.backend.entity.Payment;
import com.ridemitra.backend.entity.RideRequest;
import com.ridemitra.backend.entity.enums.PaymentStatus;
import com.ridemitra.backend.entity.enums.PaymentType;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Sanitized payment transaction DTO.
 */
public record PaymentResponse(
        Long paymentId,
        String transactionReference,
        Long bookingId,
        String bookingReference,
        PaymentType paymentType,
        String gatewayProvider,
        String gatewayOrderId,
        String gatewayPaymentId,
        BigDecimal amount,
        String currency,
        PaymentStatus status,
        String failureReason,
        Instant paidAt,
        Instant createdAt,
        Long rideRequestId
) {
    public PaymentResponse(
            Long paymentId,
            String transactionReference,
            Long bookingId,
            String bookingReference,
            PaymentType paymentType,
            String gatewayProvider,
            String gatewayOrderId,
            String gatewayPaymentId,
            BigDecimal amount,
            String currency,
            PaymentStatus status,
            String failureReason,
            Instant paidAt,
            Instant createdAt
    ) {
        this(
                paymentId, transactionReference, bookingId, bookingReference,
                paymentType, gatewayProvider, gatewayOrderId, gatewayPaymentId,
                amount, currency, status, failureReason, paidAt, createdAt, null
        );
    }

    public static PaymentResponse from(Payment payment) {
        return from(payment, payment.getBooking(), payment.getRideRequest());
    }

    public static PaymentResponse from(Payment payment, Booking booking) {
        return from(payment, booking, payment.getRideRequest());
    }

    public static PaymentResponse from(Payment payment, Booking booking, RideRequest rideRequest) {
        Long bId = booking != null ? booking.getId() : null;
        Long rId = rideRequest != null ? rideRequest.getId() : null;
        String ref = booking != null
                ? booking.getBookingReference()
                : (rideRequest != null ? rideRequest.getRequestReference() : null);
        return new PaymentResponse(
                payment.getId(),
                payment.getTransactionReference(),
                bId,
                ref,
                payment.getPaymentType(),
                payment.getGatewayProvider(),
                payment.getGatewayOrderId(),
                payment.getGatewayPaymentId(),
                payment.getAmount(),
                payment.getCurrency(),
                payment.getStatus(),
                payment.getFailureReason(),
                payment.getPaidAt(),
                payment.getCreatedAt(),
                rId
        );
    }
}
