package com.tomato.live.common.event;

import java.util.UUID;

public record RiderLocationChangedEvent(
        UUID riderId
) {
}