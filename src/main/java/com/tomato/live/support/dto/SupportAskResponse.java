package com.tomato.live.support.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.tomato.live.support.enums.DelayReason;

import java.util.UUID;

public record SupportAskResponse(

        String answer,

        @JsonProperty("order_id")
        UUID orderId,

        String status,

        @JsonProperty("delay_reason")
        DelayReason delayReason,

        @JsonProperty("eta_seconds")
        Long etaSeconds

) {
}