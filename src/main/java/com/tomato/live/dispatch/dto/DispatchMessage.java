package com.tomato.live.dispatch.dto;

import com.tomato.live.dispatch.enums.DispatchEventType;

import java.util.UUID;

public record DispatchMessage(

        UUID eventId,

        DispatchEventType eventType,

        UUID aggregateId

) {
}