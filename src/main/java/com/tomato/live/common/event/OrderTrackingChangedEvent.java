package com.tomato.live.common.event;

import java.util.UUID;

public record OrderTrackingChangedEvent(
        UUID orderId
) {
}