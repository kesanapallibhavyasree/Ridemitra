package com.ridemitra.backend.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.UUID;

/**
 * Credential-free default sandbox payment gateway for local development and testing.
 * Uses HMAC-SHA256 verification without storing or requiring live gateway credentials.
 */
@Component
@ConditionalOnProperty(name = "app.payment.gateway.provider", havingValue = "sandbox", matchIfMissing = true)
public class SandboxPaymentGatewayClient implements PaymentGatewayClient {

    private final String sandboxHmacSecret;

    public SandboxPaymentGatewayClient(
            @Value("${app.payment.sandbox.hmac-secret:ridemitra-sandbox-hmac-dev-key}") String sandboxHmacSecret
    ) {
        this.sandboxHmacSecret = sandboxHmacSecret;
    }

    @Override
    public String getProviderName() {
        return "SANDBOX";
    }

    @Override
    public GatewayOrderResult createOrder(String transactionReference, BigDecimal amount, String currency) {
        String orderId = "ord_sbx_" + UUID.randomUUID().toString().replace("-", "").substring(0, 14);
        return new GatewayOrderResult(orderId, "CREATED");
    }

    @Override
    public boolean verifyPaymentSignature(String gatewayOrderId, String gatewayPaymentId, String signature) {
        if (gatewayOrderId == null || gatewayPaymentId == null || signature == null || signature.isBlank()) {
            return false;
        }
        String expected = computeHmacSha256(gatewayOrderId + "|" + gatewayPaymentId, sandboxHmacSecret);
        return MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                signature.trim().getBytes(StandardCharsets.UTF_8)
        );
    }

    @Override
    public boolean verifyWebhookSignature(String rawPayload, String signatureHeader) {
        if (rawPayload == null || signatureHeader == null || signatureHeader.isBlank()) {
            return false;
        }
        String expected = computeHmacSha256(rawPayload, sandboxHmacSecret);
        return MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                signatureHeader.trim().getBytes(StandardCharsets.UTF_8)
        );
    }

    @Override
    public GatewayRefundResult initiateRefund(String gatewayPaymentId, BigDecimal refundAmount, String refundReference) {
        if (gatewayPaymentId != null && gatewayPaymentId.contains("FAIL_REFUND")) {
            return new GatewayRefundResult(false, null, "Simulated sandbox gateway refund failure.");
        }
        String refundId = "rfnd_sbx_" + UUID.randomUUID().toString().replace("-", "").substring(0, 14);
        return new GatewayRefundResult(true, refundId, null);
    }

    public static String computeHmacSha256(String payload, String secret) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            SecretKeySpec keySpec = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
            mac.init(keySpec);
            byte[] hash = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to compute HMAC-SHA256 signature.", ex);
        }
    }
}
