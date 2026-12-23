package com.tomato.live.payment.controller;

import com.tomato.live.common.exception.BusinessException;
import com.tomato.live.payment.dto.PaymentWebhookRequest;
import com.tomato.live.payment.dto.PaymentWebhookResponse;
import com.tomato.live.payment.service.PaymentService;
import com.tomato.live.payment.service.PaymentSignatureVerifier;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import java.util.Set;

@RestController
@RequestMapping("/api/payments")
@RequiredArgsConstructor
public class PaymentWebhookController {

    private final PaymentSignatureVerifier signatureVerifier;
    private final PaymentService paymentService;
    private final ObjectMapper objectMapper;
    private final Validator validator;

    @PostMapping(
            value = "/webhook",
            consumes = MediaType.APPLICATION_JSON_VALUE
    )
    public ResponseEntity<PaymentWebhookResponse> handleWebhook(

            @RequestHeader(
                    value = "X-Signature",
                    required = false
            )
            String signature,

            @RequestBody byte[] rawBody) {

        signatureVerifier.verify(signature, rawBody);

        PaymentWebhookRequest request;

        try {
            request = objectMapper.readValue(
                    rawBody,
                    PaymentWebhookRequest.class
            );
        } catch (JacksonException ex) {
            throw new BusinessException(
                    "INVALID_REQUEST_BODY",
                    "Invalid payment webhook request body"
            );
        }

        if (request == null) {
            throw new BusinessException(
                    "INVALID_REQUEST_BODY",
                    "Payment webhook request body is required"
            );
        }

        Set<ConstraintViolation<PaymentWebhookRequest>>
                violations = validator.validate(request);

        if (!violations.isEmpty()) {
            throw new ConstraintViolationException(violations);
        }

        return ResponseEntity.ok(
                paymentService.processPayment(request)
        );
    }
}