package com.tomato.live.payment.controller;

import com.tomato.live.common.exception.BusinessException;
import com.tomato.live.payment.dto.PaymentWebhookRequest;
import com.tomato.live.payment.dto.PaymentWebhookResponse;
import com.tomato.live.payment.service.PaymentService;
import com.tomato.live.payment.service.PaymentSignatureVerifier;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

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
@Tag(
        name = "Payments",
        description = "Signed and idempotent payment webhook processing"
)
public class PaymentWebhookController {

    private final PaymentSignatureVerifier signatureVerifier;
    private final PaymentService paymentService;
    private final ObjectMapper objectMapper;
    private final Validator validator;

    @Operation(
            summary = "Process a signed payment webhook",
            description = """
                    Processes payment events from a trusted payment provider.

                    This endpoint uses HMAC-SHA256 authentication instead
                    of JWT authentication.

                    The X-Signature header must contain the Unix timestamp
                    in seconds and the hexadecimal HMAC-SHA256 signature.

                    Header format:
                    t=<timestamp>,v1=<signature>

                    The signed message consists of the timestamp,
                    a period and the exact raw request body.

                    The signature must be generated using the configured
                    PAYMENT_WEBHOOK_SECRET.

                    Timestamp validation protects against stale requests.
                    Payment event identifiers prevent duplicate processing.

                    Successful payment allows the restaurant to accept
                    the corresponding order.

                    Changing the request body after signing invalidates
                    the signature.
                    """,
            requestBody =
            @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    required = true,
                    description = """
                                    Payment event JSON payload.
                                    Sign the exact bytes transmitted.
                                    """,
                    content = @Content(
                            mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(
                                    implementation = PaymentWebhookRequest.class
                            )
                    )
            )
    )
    @ApiResponse(responseCode = "200", description = "Payment event processed or duplicate event handled")
    @ApiResponse(responseCode = "400", description = "Invalid payment request")
    @ApiResponse(responseCode = "401", description = "Missing, invalid or expired payment signature")
    @ApiResponse(responseCode = "404", description = "Referenced order not found")
    @ApiResponse(responseCode = "409", description = "Payment or order state conflict")
    @PostMapping(
            value = "/webhook",
            consumes = MediaType.APPLICATION_JSON_VALUE
    )
    public ResponseEntity<PaymentWebhookResponse> handleWebhook(

            @Parameter(
                    name = "X-Signature",
                    in = ParameterIn.HEADER,
                    required = true,
                    description = """
                            Timestamp and HMAC-SHA256 signature.
                            Generate using the exact raw request body
                            and the configured webhook secret.
                            """,
                    example = "t=1798300000,v1=<hex-hmac-sha256>"
            )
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