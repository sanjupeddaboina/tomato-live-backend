
package com.tomato.live.dispatch.service;

import com.tomato.live.actor.entity.Restaurant;
import com.tomato.live.actor.entity.Rider;
import com.tomato.live.common.exception.ConflictException;
import com.tomato.live.common.service.TravelTimeCalculator;
import com.tomato.live.order.entity.Order;
import com.tomato.live.order.enums.OrderStatus;
import com.tomato.live.order.repository.OrderRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class BatchDeliveryServiceTest {

    private final OrderRepository orderRepository =
            mock(OrderRepository.class);

    private final TravelTimeCalculator calculator =
            new TravelTimeCalculator(1.3, 20.0, 15, 5);

    private final BatchDeliveryService service =
            new BatchDeliveryService(orderRepository, calculator);

    private Restaurant restaurant;
    private Rider rider;
    private Order first;
    private Order second;

    @BeforeEach
    void setUp() {

        restaurant = Restaurant.builder()
                .id(UUID.randomUUID())
                .latitude(17.4900)
                .longitude(78.3200)
                .build();

        rider = Rider.builder()
                .id(UUID.randomUUID())
                .capacity(2)
                .activeLoad(2)
                .build();

        first = createOrder(17.4950, 78.3250);
        second = createOrder(17.4970, 78.3270);

        when(orderRepository.findByRider_IdAndStatusIn(
                rider.getId(),
                List.of(OrderStatus.READY, OrderStatus.PICKED_UP)
        )).thenReturn(List.of(first, second));
    }

    @Test
    void shouldIdentifyBatchPartner() {

        Order partner = service.getBatchPartner(first)
                .orElseThrow();

        assertEquals(second.getId(), partner.getId());
    }

    @Test
    void shouldSelectNearestDestinationFirst() {

        assertEquals(
                first.getId(),
                service.getFirstDelivery(second, first).getId()
        );
    }

    @Test
    void shouldRejectDeliveryBeforeBothPickups() {

        second.setStatus(OrderStatus.READY);

        ConflictException exception = assertThrows(
                ConflictException.class,
                () -> service.validateDelivery(first)
        );

        assertEquals(
                "BATCH_PICKUP_INCOMPLETE",
                exception.getCode()
        );
    }

    @Test
    void shouldRejectIncorrectDeliverySequence() {

        ConflictException exception = assertThrows(
                ConflictException.class,
                () -> service.validateDelivery(second)
        );

        assertEquals(
                "BATCH_DELIVERY_SEQUENCE",
                exception.getCode()
        );
    }

    @Test
    void shouldAllowFirstScheduledDelivery() {

        assertDoesNotThrow(
                () -> service.validateDelivery(first)
        );
    }

    @Test
    void shouldAllowRemainingOrderAfterFirstDelivery() {

        first.setStatus(OrderStatus.DELIVERED);

        when(orderRepository.findByRider_IdAndStatusIn(
                rider.getId(),
                List.of(OrderStatus.READY, OrderStatus.PICKED_UP)
        )).thenReturn(List.of(second));

        assertDoesNotThrow(
                () -> service.validateDelivery(second)
        );
    }

    @Test
    void shouldIncludeFirstDestinationInSecondOrderRoute() {

        double riderLat = restaurant.getLatitude();
        double riderLng = restaurant.getLongitude();

        double expected =
                calculator.calculateRoadDistanceKm(
                        riderLat,
                        riderLng,
                        first.getDropLat(),
                        first.getDropLng()
                )
                        +
                        calculator.calculateRoadDistanceKm(
                                first.getDropLat(),
                                first.getDropLng(),
                                second.getDropLat(),
                                second.getDropLng()
                        );

        double actual = service.calculateRemainingDistance(
                second, riderLat, riderLng
        );

        assertEquals(expected, actual, 0.000001);
    }

    @Test
    void shouldIncludeRestaurantPickupInRemainingRoute() {

        first.setStatus(OrderStatus.READY);
        second.setStatus(OrderStatus.READY);

        double riderLat = 17.4850;
        double riderLng = 78.3150;

        double expected =
                calculator.calculateRoadDistanceKm(
                        riderLat,
                        riderLng,
                        restaurant.getLatitude(),
                        restaurant.getLongitude()
                )
                        +
                        calculator.calculateRoadDistanceKm(
                                restaurant.getLatitude(),
                                restaurant.getLongitude(),
                                first.getDropLat(),
                                first.getDropLng()
                        );

        double actual = service.calculateRemainingDistance(
                first, riderLat, riderLng
        );

        assertEquals(expected, actual, 0.000001);
    }

    private Order createOrder(double latitude, double longitude) {

        return Order.builder()
                .id(UUID.randomUUID())
                .restaurant(restaurant)
                .rider(rider)
                .status(OrderStatus.PICKED_UP)
                .paidAt(Instant.now())
                .dropLat(latitude)
                .dropLng(longitude)
                .build();
    }
}
