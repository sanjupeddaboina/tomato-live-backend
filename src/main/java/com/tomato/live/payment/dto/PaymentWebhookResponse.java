package com.tomato.live.payment.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.UUID;

public record PaymentWebhookResponse(

        @JsonProperty("event_id")
        String eventId,

        @JsonProperty("order_id")
        UUID orderId,

        String status,

        String message

) {
}