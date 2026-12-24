package com.tomato.live.support.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.tomato.live.support.enums.DelayReason;

import java.time.Instant;
import java.util.UUID;

public record SupportDelayDetails(

        @JsonProperty("order_id")
        UUID orderId,

        String status,

        boolean late,

        @JsonProperty("delay_reason")
        DelayReason delayReason,

        @JsonProperty("delay_seconds")
        Long delaySeconds,

        @JsonProperty("promised_at")
        Instant promisedAt,

        @JsonProperty("evaluated_at")
        Instant evaluatedAt,

        String explanation

) {
}