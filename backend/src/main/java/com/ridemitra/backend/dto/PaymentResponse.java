package com.ridemitra.backend.dto;

import com.ridemitra.backend.entity.Booking;
import com.ridemitra.backend.entity.Payment;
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
        Instant createdAt
) {
    public static PaymentResponse from(Payment payment) {
        return from(payment, payment.getBooking());
    }

    public static PaymentResponse from(Payment payment, Booking booking) {
        return new PaymentResponse(
                payment.getId(),
                payment.getTransactionReference(),
                booking.getId(),
                booking.getBookingReference(),
                payment.getPaymentType(),
                payment.getGatewayProvider(),
                payment.getGatewayOrderId(),
                payment.getGatewayPaymentId(),
                payment.getAmount(),
                payment.getCurrency(),
                payment.getStatus(),
                payment.getFailureReason(),
                payment.getPaidAt(),
                payment.getCreatedAt()
        );
    }
}
