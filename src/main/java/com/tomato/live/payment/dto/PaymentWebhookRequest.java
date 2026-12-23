package com.tomato.live.payment.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.util.UUID;

public record PaymentWebhookRequest(

        @NotBlank
        @Size(max = 255)
        String id,

        @NotBlank
        @Size(max = 100)
        String type,

        @NotNull
        @Valid
        PaymentData data

) {

    public record PaymentData(

            @NotNull
            @JsonProperty("order_id")
            UUID orderId,

            @NotNull
            @DecimalMin("0.01")
            @Digits(integer = 10, fraction = 2)
            BigDecimal amount

    ) {
    }
}