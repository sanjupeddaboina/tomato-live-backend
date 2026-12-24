package com.tomato.live.tracking.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.Instant;
import java.util.UUID;

public record TrackingEvent(

        @JsonProperty("order_id")
        UUID orderId,

        @JsonProperty("event_type")
        String eventType,

        Instant timestamp,

        Object data

) {
}