package com.tomato.live.support.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.Instant;

public record SupportOrderDetails(

        SupportOrderSummary order,

        @JsonProperty("rider_assigned")
        boolean riderAssigned,

        @JsonProperty("live_location_available")
        boolean liveLocationAvailable,

        @JsonProperty("eta_seconds")
        Long etaSeconds,

        @JsonProperty("updated_at")
        Instant updatedAt

) {
}