package com.tomato.live.support.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.tomato.live.support.enums.DelayReason;

import java.time.Instant;
import java.util.List;
import java.util.Map;

public record SupportDelayReport(

        Instant from,

        Instant to,

        @JsonProperty("evaluated_at")
        Instant evaluatedAt,

        @JsonProperty("total_orders")
        long totalOrders,

        @JsonProperty("total_late_orders")
        long totalLateOrders,

        @JsonProperty("counts_by_reason")
        Map<DelayReason, Long> countsByReason,

        @JsonProperty("late_orders")
        List<SupportDelayDetails> lateOrders

) {
}