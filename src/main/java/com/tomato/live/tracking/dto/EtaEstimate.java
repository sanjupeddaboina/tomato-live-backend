package com.tomato.live.tracking.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.Instant;

public record EtaEstimate(

        @JsonProperty("eta_minutes")
        Integer etaMinutes,

        @JsonProperty("estimated_arrival_at")
        Instant estimatedArrivalAt,

        @JsonProperty("distance_km")
        Double distanceKm,

        @JsonProperty("live_location_available")
        boolean liveLocationAvailable,

        @JsonProperty("eta_seconds")
        Long etaSeconds

) {

        // Preserve compatibility with existing callers.
        public EtaEstimate(
                Integer etaMinutes,
                Instant estimatedArrivalAt,
                Double distanceKm,
                boolean liveLocationAvailable
        ) {

                this(
                        etaMinutes,
                        estimatedArrivalAt,
                        distanceKm,
                        liveLocationAvailable,
                        etaMinutes == null
                                ? null
                                : etaMinutes * 60L
                );
        }
}