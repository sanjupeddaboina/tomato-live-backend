package com.tomato.live.order.service;

import com.tomato.live.order.dto.OrderItemResponse;
import com.tomato.live.order.dto.OrderResponse;
import com.tomato.live.order.entity.Order;
import com.tomato.live.order.entity.OrderItem;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;

@Component
public class OrderMapper {

    public OrderResponse toResponse(
            Order order,
            List<OrderItem> items) {

        List<OrderItemResponse> itemResponses =
                items.stream()
                        .map(this::toItemResponse)
                        .toList();

        return new OrderResponse(

                order.getId(),

                order.getCustomer().getId(),

                order.getRestaurant().getId(),

                order.getRider() == null
                        ? null
                        : order.getRider().getId(),

                order.getStatus(),

                order.getTotal(),

                itemResponses,

                new OrderResponse.LocationResponse(
                        order.getDropLat(),
                        order.getDropLng()
                ),

                order.getPaidAt(),

                order.getPromisedAt(),

                order.isRefundRequired(),

                order.getCreatedAt(),

                order.getUpdatedAt()
        );
    }

    private OrderItemResponse toItemResponse(
            OrderItem item) {

        BigDecimal subtotal = item.getUnitPrice()
                .multiply(
                        BigDecimal.valueOf(item.getQuantity())
                );

        return new OrderItemResponse(
                item.getId(),
                item.getName(),
                item.getQuantity(),
                item.getUnitPrice(),
                subtotal
        );
    }
}