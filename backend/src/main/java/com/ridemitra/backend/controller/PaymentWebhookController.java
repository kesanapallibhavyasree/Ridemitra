package com.ridemitra.backend.controller;

import com.ridemitra.backend.dto.PaymentResponse;
import com.ridemitra.backend.dto.PaymentWebhookRequest;
import com.ridemitra.backend.exception.InvalidRequestException;
import com.ridemitra.backend.service.PaymentService;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.ObjectMapper;

import java.util.Set;

/**
 * Public gateway webhook endpoint protected by cryptographic HMAC-SHA256 signature verification
 * and idempotent payment processing.
 */
@RestController
@RequestMapping("/api/payments")
public class PaymentWebhookController {

    private final PaymentService paymentService;
    private final ObjectMapper objectMapper;
    private final Validator validator;

    public PaymentWebhookController(
            PaymentService paymentService,
            ObjectMapper objectMapper,
            Validator validator
    ) {
        this.paymentService = paymentService;
        this.objectMapper = objectMapper;
        this.validator = validator;
    }

    @PostMapping("/webhook")
    public ResponseEntity<PaymentResponse> handleWebhook(
            @RequestHeader(name = "X-Payment-Signature", required = false) String signatureHeader,
            @RequestBody String rawPayload
    ) {
        PaymentWebhookRequest webhookRequest;
        try {
            webhookRequest = objectMapper.readValue(rawPayload, PaymentWebhookRequest.class);
        } catch (Exception ex) {
            throw new InvalidRequestException("Malformed webhook JSON payload.");
        }

        Set<ConstraintViolation<PaymentWebhookRequest>> violations = validator.validate(webhookRequest);
        if (!violations.isEmpty()) {
            throw new InvalidRequestException(violations.iterator().next().getMessage());
        }

        return ResponseEntity.ok(paymentService.handleWebhook(signatureHeader, rawPayload, webhookRequest));
    }
}
