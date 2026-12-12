package com.ridemitra.backend.dto;

import com.ridemitra.backend.entity.Refund;
import com.ridemitra.backend.entity.enums.RefundStatus;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Sanitized refund record DTO.
 */
public record RefundResponse(
        Long refundId,
        String refundReference,
        Long bookingId,
        String bookingReference,
        Long paymentId,
        BigDecimal refundAmount,
        BigDecimal refundPercentage,
        RefundStatus status,
        String gatewayRefundId,
        String reason,
        String failureReason,
        int retryCount,
        Instant processedAt,
        Instant createdAt,
        Long rideRequestId
) {
    public RefundResponse(
            Long refundId,
            String refundReference,
            Long bookingId,
            String bookingReference,
            Long paymentId,
            BigDecimal refundAmount,
            BigDecimal refundPercentage,
            RefundStatus status,
            String gatewayRefundId,
            String reason,
            String failureReason,
            int retryCount,
            Instant processedAt,
            Instant createdAt
    ) {
        this(
                refundId, refundReference, bookingId, bookingReference, paymentId,
                refundAmount, refundPercentage, status, gatewayRefundId,
                reason, failureReason, retryCount, processedAt, createdAt, null
        );
    }

    public static RefundResponse from(Refund refund) {
        Long bId = refund.getBooking() != null ? refund.getBooking().getId() : null;
        Long rId = refund.getRideRequest() != null ? refund.getRideRequest().getId() : null;
        String ref = refund.getBooking() != null
                ? refund.getBooking().getBookingReference()
                : (refund.getRideRequest() != null ? refund.getRideRequest().getRequestReference() : null);
        return new RefundResponse(
                refund.getId(),
                refund.getRefundReference(),
                bId,
                ref,
                refund.getPayment() != null ? refund.getPayment().getId() : null,
                refund.getRefundAmount(),
                refund.getRefundPercentage(),
                refund.getStatus(),
                refund.getGatewayRefundId(),
                refund.getReason(),
                refund.getFailureReason(),
                refund.getRetryCount(),
                refund.getProcessedAt(),
                refund.getCreatedAt(),
                rId
        );
    }
}
