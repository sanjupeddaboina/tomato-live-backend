package com.tomato.live.support.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record SupportOrderSummary(

        @JsonProperty("order_id")
        UUID orderId,

        String status,

        @JsonProperty("restaurant_name")
        String restaurantName,

        BigDecimal total,

        @JsonProperty("created_at")
        Instant createdAt,

        @JsonProperty("promised_at")
        Instant promisedAt,

        @JsonProperty("paid_at")
        Instant paidAt

) {
}