package com.ridemitra.backend.entity;

import com.ridemitra.backend.entity.enums.RefundStatus;
import com.ridemitra.backend.exception.InvalidRequestException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Cancellation refund record associated 1:1 with a cancelled {@link Booking}.
 * Enforces unique booking constraint to prevent duplicate refunds and supports safe retries.
 */
@Entity
@Table(
        name = "refunds",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_refunds_reference", columnNames = "refund_reference"),
                @UniqueConstraint(name = "uk_refunds_booking_id", columnNames = "booking_id"),
                @UniqueConstraint(name = "uk_refunds_ride_request_id", columnNames = "ride_request_id")
        },
        indexes = {
                @Index(name = "idx_refunds_status", columnList = "status")
        }
)
public class Refund extends BaseEntity {

    @Version
    @Column(name = "version", nullable = false)
    private Long version = 0L;

    @NotBlank
    @Size(max = 64)
    @Column(name = "refund_reference", nullable = false, length = 64)
    private String refundReference;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(
            name = "booking_id",
            foreignKey = @ForeignKey(name = "fk_refund_booking")
    )
    private Booking booking;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(
            name = "ride_request_id",
            foreignKey = @ForeignKey(name = "fk_refund_ride_request")
    )
    private RideRequest rideRequest;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(
            name = "payment_id",
            foreignKey = @ForeignKey(name = "fk_refund_payment")
    )
    private Payment payment;

    @NotNull
    @DecimalMin("0.00")
    @Column(name = "refund_amount", nullable = false, precision = 10, scale = 2)
    private BigDecimal refundAmount;

    @NotNull
    @DecimalMin("0.00")
    @Column(name = "refund_percentage", nullable = false, precision = 5, scale = 2)
    private BigDecimal refundPercentage;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private RefundStatus status;

    @Size(max = 100)
    @Column(name = "gateway_refund_id", length = 100)
    private String gatewayRefundId;

    @Size(max = 255)
    @Column(name = "reason", length = 255)
    private String reason;

    @Size(max = 255)
    @Column(name = "failure_reason", length = 255)
    private String failureReason;

    @Column(name = "retry_count", nullable = false)
    private int retryCount = 0;

    @Column(name = "processed_at")
    private Instant processedAt;

    protected Refund() {
        // Required by JPA
    }

    public Refund(
            String refundReference,
            Booking booking,
            Payment payment,
            BigDecimal refundAmount,
            BigDecimal refundPercentage,
            RefundStatus status,
            String reason
    ) {
        this.refundReference = refundReference;
        this.booking = booking;
        this.payment = payment;
        this.refundAmount = refundAmount;
        this.refundPercentage = refundPercentage;
        this.status = status;
        this.reason = reason;
    }

    public static Refund forRideRequest(
            String refundReference,
            RideRequest rideRequest,
            Payment payment,
            BigDecimal refundAmount,
            BigDecimal refundPercentage,
            RefundStatus status,
            String reason
    ) {
        Refund refund = new Refund();
        refund.refundReference = refundReference;
        refund.rideRequest = rideRequest;
        refund.payment = payment;
        refund.refundAmount = refundAmount;
        refund.refundPercentage = refundPercentage;
        refund.status = status;
        refund.reason = reason;
        return refund;
    }

    public void markProcessed(String gatewayRefundId, Instant processedAt) {
        if (status == RefundStatus.PROCESSED) {
            return;
        }
        if (status != RefundStatus.INITIATED && status != RefundStatus.FAILED) {
            throw new InvalidRequestException("Cannot mark refund as PROCESSED from status: " + status + ".");
        }
        this.gatewayRefundId = gatewayRefundId;
        this.status = RefundStatus.PROCESSED;
        this.failureReason = null;
        this.processedAt = processedAt != null ? processedAt : Instant.now();
    }

    public void markFailed(String reason) {
        if (status == RefundStatus.PROCESSED || status == RefundStatus.NOT_APPLICABLE) {
            throw new InvalidRequestException("Cannot mark refund as FAILED from status: " + status + ".");
        }
        this.status = RefundStatus.FAILED;
        this.failureReason = reason;
        this.retryCount += 1;
    }

    public Long getVersion() {
        return version;
    }

    public String getRefundReference() {
        return refundReference;
    }

    public Booking getBooking() {
        return booking;
    }

    public RideRequest getRideRequest() {
        return rideRequest;
    }

    public Payment getPayment() {
        return payment;
    }

    public BigDecimal getRefundAmount() {
        return refundAmount;
    }

    public BigDecimal getRefundPercentage() {
        return refundPercentage;
    }

    public RefundStatus getStatus() {
        return status;
    }

    public String getGatewayRefundId() {
        return gatewayRefundId;
    }

    public String getReason() {
        return reason;
    }

    public String getFailureReason() {
        return failureReason;
    }

    public int getRetryCount() {
        return retryCount;
    }

    public Instant getProcessedAt() {
        return processedAt;
    }
}
