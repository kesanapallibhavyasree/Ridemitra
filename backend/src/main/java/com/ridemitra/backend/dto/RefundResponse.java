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
        Instant createdAt
) {
    public static RefundResponse from(Refund refund) {
        return new RefundResponse(
                refund.getId(),
                refund.getRefundReference(),
                refund.getBooking().getId(),
                refund.getBooking().getBookingReference(),
                refund.getPayment() != null ? refund.getPayment().getId() : null,
                refund.getRefundAmount(),
                refund.getRefundPercentage(),
                refund.getStatus(),
                refund.getGatewayRefundId(),
                refund.getReason(),
                refund.getFailureReason(),
                refund.getRetryCount(),
                refund.getProcessedAt(),
                refund.getCreatedAt()
        );
    }
}
