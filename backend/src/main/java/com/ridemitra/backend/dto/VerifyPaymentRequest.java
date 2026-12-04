package com.ridemitra.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Request payload to verify a gateway payment callback using HMAC signature validation.
 */
public record VerifyPaymentRequest(
        @NotBlank(message = "Transaction reference is required.")
        @Size(max = 64)
        String transactionReference,

        @NotBlank(message = "Gateway order ID is required.")
        @Size(max = 100)
        String gatewayOrderId,

        @NotBlank(message = "Gateway payment ID is required.")
        @Size(max = 100)
        String gatewayPaymentId,

        @NotBlank(message = "Gateway signature is required.")
        @Size(max = 256)
        String gatewaySignature
) {}
