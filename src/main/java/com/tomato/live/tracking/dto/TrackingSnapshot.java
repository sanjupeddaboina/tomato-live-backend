package com.tomato.live.tracking.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.Instant;
import java.util.UUID;

public record TrackingSnapshot(

        @JsonProperty("order_id")
        UUID orderId,

        String status,

        @JsonProperty("rider_id")
        UUID riderId,

        @JsonProperty("rider_location")
        Position riderLocation,

        @JsonProperty("restaurant_location")
        Position restaurantLocation,

        @JsonProperty("drop_location")
        Position dropLocation,

        @JsonProperty("eta_seconds")
        Long etaSeconds,

        @JsonProperty("eta")
        EtaEstimate eta,

        @JsonProperty("promised_at")
        Instant promisedAt,

        @JsonProperty("paid_at")
        Instant paidAt,

        @JsonProperty("updated_at")
        Instant updatedAt

) {

    public record Position(
            double lat,
            double lng
    ) {
    }
}