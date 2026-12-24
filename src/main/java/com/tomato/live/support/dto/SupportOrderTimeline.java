package com.tomato.live.support.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record SupportOrderTimeline(

        @JsonProperty("order_id")
        UUID orderId,

        String status,

        @JsonProperty("created_at")
        Instant createdAt,

        @JsonProperty("promised_at")
        Instant promisedAt,

        @JsonProperty("paid_at")
        Instant paidAt,

        @JsonProperty("updated_at")
        Instant updatedAt,

        List<SupportOrderEvent> events

) {
}