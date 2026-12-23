package com.tomato.live.location.dto;

import java.time.Instant;
import java.util.UUID;

public record RiderLocation(
        UUID riderId,
        double lat,
        double lng,
        Instant lastSeen
) {
}