package com.tomato.live.support.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.Instant;

public record SupportOrderEvent(

        @JsonProperty("event_type")
        String eventType,

        @JsonProperty("from_status")
        String fromStatus,

        @JsonProperty("to_status")
        String toStatus,

        @JsonProperty("created_at")
        Instant createdAt

) {
}