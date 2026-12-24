package com.tomato.live.order.service;

import com.tomato.live.actor.entity.Restaurant;
import com.tomato.live.actor.entity.User;
import com.tomato.live.actor.enums.Role;
import com.tomato.live.actor.repository.RestaurantRepository;
import com.tomato.live.actor.repository.UserRepository;
import com.tomato.live.auth.security.AuthenticatedActor;
import com.tomato.live.auth.security.AuthenticatedActorProvider;
import com.tomato.live.common.exception.BusinessException;
import com.tomato.live.common.exception.IdempotencyConflictException;
import com.tomato.live.common.exception.ResourceNotFoundException;
import com.tomato.live.common.service.TravelTimeCalculator;
import com.tomato.live.order.dto.CreateOrderRequest;
import com.tomato.live.order.dto.OrderResponse;
import com.tomato.live.order.entity.Order;
import com.tomato.live.order.entity.OrderEvent;
import com.tomato.live.order.entity.OrderItem;
import com.tomato.live.order.enums.OrderStatus;
import com.tomato.live.order.repository.OrderEventRepository;
import com.tomato.live.order.repository.OrderItemRepository;
import com.tomato.live.order.repository.OrderRepository;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class OrderService {

    private static final BigDecimal MAX_ORDER_TOTAL =
            new BigDecimal("9999999999.99");

    private static final double MAX_GEO_LATITUDE =
            85.05112878;

    private final OrderRepository orderRepository;

    private final OrderItemRepository orderItemRepository;

    private final OrderEventRepository orderEventRepository;

    private final UserRepository userRepository;

    private final RestaurantRepository restaurantRepository;

    private final AuthenticatedActorProvider actorProvider;

    private final OrderRequestHasher requestHasher;

    private final OrderMapper orderMapper;

    private final TravelTimeCalculator travelTimeCalculator;

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public OrderResponse createOrder(
            String idempotencyKey,
            CreateOrderRequest request
    ) {

        actorProvider.requireRole(Role.CUSTOMER);

        AuthenticatedActor actor =
                actorProvider.getCurrentActor();

        UUID customerId = actor.userId();

        String key = validateIdempotencyKey(
                idempotencyKey
        );

        validateLocation(request.drop());

        String requestHash =
                requestHasher.generateHash(request);

        // Fast path for previously completed requests.
        Optional<Order> existingOrder =
                orderRepository
                        .findByCustomer_IdAndIdempotencyKey(
                                customerId,
                                key
                        );

        if (existingOrder.isPresent()) {

            return handleExistingOrder(
                    existingOrder.get(),
                    requestHash
            );
        }

        User customer = userRepository.findById(customerId)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "CUSTOMER_NOT_FOUND",
                                "Customer account was not found"
                        )
                );

        Restaurant restaurant =
                restaurantRepository
                        .findById(request.restaurantId())
                        .orElseThrow(() ->
                                new ResourceNotFoundException(
                                        "RESTAURANT_NOT_FOUND",
                                        "Restaurant was not found"
                                )
                        );

        BigDecimal total = calculateTotal(request.items());

        Instant now = Instant.now();

        // Calculate the promised delivery time using
        // the shared configurable travel-time model.
        Instant promisedAt =
                travelTimeCalculator.calculatePromisedAt(
                        now,
                        restaurant.getLatitude(),
                        restaurant.getLongitude(),
                        request.drop().lat(),
                        request.drop().lng()
                );

        UUID orderId = UUID.randomUUID();

        // Atomic database insert.
        int inserted = orderRepository.insertOrderIfAbsent(
                orderId,
                customer.getId(),
                restaurant.getId(),
                total,
                request.drop().lat(),
                request.drop().lng(),
                key,
                requestHash,
                promisedAt,
                now
        );

        // Another concurrent request created the order.
        if (inserted == 0) {

            Order concurrentOrder = orderRepository
                    .findByCustomer_IdAndIdempotencyKey(
                            customerId,
                            key
                    )
                    .orElseThrow(() ->
                            new IllegalStateException(
                                    "Existing idempotent order "
                                            + "could not be retrieved"
                            )
                    );

            return handleExistingOrder(
                    concurrentOrder,
                    requestHash
            );
        }

        Order order = orderRepository.findById(orderId)
                .orElseThrow(() ->
                        new IllegalStateException(
                                "Created order could not be retrieved"
                        )
                );

        List<OrderItem> items = new ArrayList<>();

        for (CreateOrderRequest.ItemRequest itemRequest
                : request.items()) {

            OrderItem item = OrderItem.builder()
                    .order(order)
                    .name(itemRequest.name().trim())
                    .quantity(itemRequest.quantity())
                    .unitPrice(
                            itemRequest.unitPrice()
                                    .setScale(
                                            2,
                                            RoundingMode.UNNECESSARY
                                    )
                    )
                    .build();

            items.add(item);
        }

        List<OrderItem> savedItems =
                orderItemRepository.saveAll(items);

        OrderEvent event = OrderEvent.builder()
                .order(order)
                .eventType("ORDER_CREATED")
                .fromStatus(null)
                .toStatus(OrderStatus.PLACED)
                .actor(customer)
                .description("Order placed by customer")
                .build();

        orderEventRepository.save(event);

        return orderMapper.toResponse(
                order,
                savedItems
        );
    }

    private OrderResponse handleExistingOrder(
            Order order,
            String requestHash
    ) {

        if (!order.getRequestHash().equals(requestHash)) {

            throw new IdempotencyConflictException(
                    "The idempotency key has already been used "
                            + "with different order details"
            );
        }

        List<OrderItem> items =
                orderItemRepository.findByOrder_Id(
                        order.getId()
                );

        return orderMapper.toResponse(
                order,
                items
        );
    }

    private BigDecimal calculateTotal(
            List<CreateOrderRequest.ItemRequest> items
    ) {

        BigDecimal total = BigDecimal.ZERO;

        for (CreateOrderRequest.ItemRequest item : items) {

            BigDecimal subtotal = item.unitPrice()
                    .multiply(
                            BigDecimal.valueOf(item.quantity())
                    );

            total = total.add(subtotal);
        }

        if (total.signum() <= 0
                || total.compareTo(MAX_ORDER_TOTAL) > 0) {

            throw new BusinessException(
                    "INVALID_ORDER_TOTAL",
                    "Order total is outside the supported range"
            );
        }

        return total.setScale(
                2,
                RoundingMode.UNNECESSARY
        );
    }

    private String validateIdempotencyKey(String key) {

        if (key == null
                || key.isBlank()
                || key.length() > 255
                || key.chars().anyMatch(
                c -> c < 33 || c > 126
        )) {

            throw new BusinessException(
                    "INVALID_IDEMPOTENCY_KEY",
                    "Idempotency-Key must contain between "
                            + "1 and 255 visible ASCII characters"
            );
        }

        return key;
    }

    private void validateLocation(
            CreateOrderRequest.LocationRequest location
    ) {

        double latitude = location.lat();

        double longitude = location.lng();

        if (!Double.isFinite(latitude)
                || !Double.isFinite(longitude)
                || latitude < -MAX_GEO_LATITUDE
                || latitude > MAX_GEO_LATITUDE
                || longitude < -180.0
                || longitude > 180.0) {

            throw new BusinessException(
                    "INVALID_DELIVERY_LOCATION",
                    "Delivery coordinates are outside "
                            + "the supported range"
            );
        }
    }
}