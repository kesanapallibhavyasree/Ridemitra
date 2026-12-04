package com.ridemitra.backend.service;

import java.math.BigDecimal;

/**
 * Replaceable payment gateway abstraction allowing credential-free sandbox testing
 * during development and future Razorpay integration via environment variables.
 */
public interface PaymentGatewayClient {

    String getProviderName();

    GatewayOrderResult createOrder(String transactionReference, BigDecimal amount, String currency);

    boolean verifyPaymentSignature(String gatewayOrderId, String gatewayPaymentId, String signature);

    boolean verifyWebhookSignature(String rawPayload, String signatureHeader);

    GatewayRefundResult initiateRefund(String gatewayPaymentId, BigDecimal refundAmount, String refundReference);

    record GatewayOrderResult(String gatewayOrderId, String status) {}

    record GatewayRefundResult(boolean success, String gatewayRefundId, String failureReason) {}
}
