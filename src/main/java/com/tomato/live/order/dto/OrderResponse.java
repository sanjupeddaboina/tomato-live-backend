package com.tomato.live.order.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.tomato.live.order.enums.OrderStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record OrderResponse(

        UUID id,

        @JsonProperty("customer_id")
        UUID customerId,

        @JsonProperty("restaurant_id")
        UUID restaurantId,

        @JsonProperty("rider_id")
        UUID riderId,

        OrderStatus status,

        BigDecimal total,

        List<OrderItemResponse> items,

        LocationResponse drop,

        @JsonProperty("paid_at")
        Instant paidAt,

        @JsonProperty("promised_at")
        Instant promisedAt,

        @JsonProperty("refund_required")
        boolean refundRequired,

        @JsonProperty("created_at")
        Instant createdAt,

        @JsonProperty("updated_at")
        Instant updatedAt

) {

    public record LocationResponse(
            double lat,
            double lng
    ) {
    }
}