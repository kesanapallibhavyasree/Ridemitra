package com.ridemitra.backend.entity;

import com.ridemitra.backend.entity.enums.PaymentStatus;
import com.ridemitra.backend.entity.enums.PaymentType;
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
 * Payment transaction linked to a RideMitra {@link Booking}.
 * Never stores card numbers, CVVs, or sensitive payment credentials.
 */
@Entity
@Table(
        name = "payments",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_payments_tx_ref", columnNames = "transaction_reference"),
                @UniqueConstraint(name = "uk_payments_idempotency_key", columnNames = "idempotency_key"),
                @UniqueConstraint(name = "uk_payments_gateway_payment_id", columnNames = "gateway_payment_id")
        },
        indexes = {
                @Index(name = "idx_payments_booking_type", columnList = "booking_id, payment_type"),
                @Index(name = "idx_payments_ride_request_type", columnList = "ride_request_id, payment_type"),
                @Index(name = "idx_payments_status", columnList = "status")
        }
)
public class Payment extends BaseEntity {

    @Version
    @Column(name = "version", nullable = false)
    private Long version = 0L;

    @NotBlank
    @Size(max = 64)
    @Column(name = "transaction_reference", nullable = false, length = 64)
    private String transactionReference;

    @NotBlank
    @Size(max = 64)
    @Column(name = "idempotency_key", nullable = false, length = 64)
    private String idempotencyKey;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(
            name = "booking_id",
            foreignKey = @ForeignKey(name = "fk_payment_booking")
    )
    private Booking booking;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(
            name = "ride_request_id",
            foreignKey = @ForeignKey(name = "fk_payment_ride_request")
    )
    private RideRequest rideRequest;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "payment_type", nullable = false, length = 30)
    private PaymentType paymentType;

    @NotBlank
    @Size(max = 30)
    @Column(name = "gateway_provider", nullable = false, length = 30)
    private String gatewayProvider;

    @Size(max = 100)
    @Column(name = "gateway_order_id", length = 100)
    private String gatewayOrderId;

    @Size(max = 100)
    @Column(name = "gateway_payment_id", length = 100)
    private String gatewayPaymentId;

    @NotNull
    @DecimalMin("0.01")
    @Column(name = "amount", nullable = false, precision = 10, scale = 2)
    private BigDecimal amount;

    @NotBlank
    @Size(max = 3)
    @Column(name = "currency", nullable = false, length = 3)
    private String currency = "INR";

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private PaymentStatus status = PaymentStatus.INITIATED;

    @Size(max = 255)
    @Column(name = "failure_reason", length = 255)
    private String failureReason;

    @Column(name = "paid_at")
    private Instant paidAt;

    protected Payment() {
        // Required by JPA
    }

    public Payment(
            String transactionReference,
            String idempotencyKey,
            Booking booking,
            PaymentType paymentType,
            String gatewayProvider,
            String gatewayOrderId,
            BigDecimal amount,
            String currency
    ) {
        this.transactionReference = transactionReference;
        this.idempotencyKey = idempotencyKey;
        this.booking = booking;
        this.paymentType = paymentType;
        this.gatewayProvider = gatewayProvider;
        this.gatewayOrderId = gatewayOrderId;
        this.amount = amount;
        this.currency = currency != null ? currency : "INR";
        this.status = PaymentStatus.INITIATED;
    }

    public Payment(
            String transactionReference,
            String idempotencyKey,
            RideRequest rideRequest,
            PaymentType paymentType,
            String gatewayProvider,
            String gatewayOrderId,
            BigDecimal amount,
            String currency
    ) {
        this.transactionReference = transactionReference;
        this.idempotencyKey = idempotencyKey;
        this.rideRequest = rideRequest;
        this.paymentType = paymentType;
        this.gatewayProvider = gatewayProvider;
        this.gatewayOrderId = gatewayOrderId;
        this.amount = amount;
        this.currency = currency != null ? currency : "INR";
        this.status = PaymentStatus.INITIATED;
    }

    public void assignConvertedBooking(Booking convertedBooking) {
        if (convertedBooking == null) {
            throw new InvalidRequestException("Converted booking must not be null.");
        }
        this.booking = convertedBooking;
    }

    public void markCaptured(String gatewayPaymentId, Instant paidAt) {
        if (status == PaymentStatus.CAPTURED) {
            return;
        }
        if (status != PaymentStatus.INITIATED && status != PaymentStatus.AUTHORIZED) {
            throw new InvalidRequestException("Cannot capture payment in status: " + status + ".");
        }
        this.gatewayPaymentId = gatewayPaymentId;
        this.status = PaymentStatus.CAPTURED;
        this.failureReason = null;
        this.paidAt = paidAt != null ? paidAt : Instant.now();
    }

    public void markFailed(String reason) {
        if (status == PaymentStatus.CAPTURED || status == PaymentStatus.REFUNDED || status == PaymentStatus.PARTIALLY_REFUNDED) {
            throw new InvalidRequestException("Cannot mark already captured/refunded payment as FAILED.");
        }
        this.status = PaymentStatus.FAILED;
        this.failureReason = reason;
    }

    public void markRefunded(boolean partial) {
        if (status != PaymentStatus.CAPTURED && status != PaymentStatus.PARTIALLY_REFUNDED) {
            throw new InvalidRequestException("Only CAPTURED payments can be refunded.");
        }
        this.status = partial ? PaymentStatus.PARTIALLY_REFUNDED : PaymentStatus.REFUNDED;
    }

    public Long getVersion() {
        return version;
    }

    public String getTransactionReference() {
        return transactionReference;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public Booking getBooking() {
        return booking;
    }

    public RideRequest getRideRequest() {
        return rideRequest;
    }

    public PaymentType getPaymentType() {
        return paymentType;
    }

    public String getGatewayProvider() {
        return gatewayProvider;
    }

    public String getGatewayOrderId() {
        return gatewayOrderId;
    }

    public String getGatewayPaymentId() {
        return gatewayPaymentId;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public String getCurrency() {
        return currency;
    }

    public PaymentStatus getStatus() {
        return status;
    }

    public String getFailureReason() {
        return failureReason;
    }

    public Instant getPaidAt() {
        return paidAt;
    }
}
