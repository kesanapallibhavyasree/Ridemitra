package com.ridemitra.backend.dto;

import com.ridemitra.backend.entity.enums.PaymentType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Request payload to initiate a booking payment (amount is always computed on the backend).
 */
public record InitiatePaymentRequest(
        @NotNull(message = "Booking ID is required.")
        Long bookingId,

        @NotNull(message = "Payment type is required.")
        PaymentType paymentType,

        @NotBlank(message = "Idempotency key is required.")
        @Size(min = 8, max = 64, message = "Idempotency key must be between 8 and 64 characters.")
        String idempotencyKey
) {}
