package com.ridemitra.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Gateway webhook notification payload verified via HMAC-SHA256 signature header.
 */
public record PaymentWebhookRequest(
        @NotBlank(message = "Event type is required.")
        String eventType,

        @NotBlank(message = "Transaction reference is required.")
        @Size(max = 64)
        String transactionReference,

        @NotBlank(message = "Gateway order ID is required.")
        @Size(max = 100)
        String gatewayOrderId,

        @Size(max = 100)
        String gatewayPaymentId,

        @Size(max = 255)
        String failureReason
) {}
