package com.tomato.live.order.dto;

import com.tomato.live.order.enums.OrderStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record UpdateOrderStatusRequest(

        @NotNull
        OrderStatus status,

        @Size(max = 300)
        String reason

) {
}