
package com.tomato.live.dispatch.service;

import com.tomato.live.actor.entity.Restaurant;
import com.tomato.live.common.service.TravelTimeCalculator;
import com.tomato.live.order.entity.Order;
import com.tomato.live.order.enums.OrderStatus;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class BatchCompatibilityServiceTest {

    private final TravelTimeCalculator calculator =
            new TravelTimeCalculator(1.3, 20.0, 15, 5);

    private final BatchCompatibilityService service =
            new BatchCompatibilityService(calculator, 2.0, 300);

    private final Restaurant restaurant = Restaurant.builder()
            .id(UUID.randomUUID())
            .latitude(17.4900)
            .longitude(78.3200)
            .build();

    @Test
    void shouldBatchCompatibleOrders() {

        Order first = createOrder(17.4950, 78.3250);
        Order second = createOrder(17.4970, 78.3270);

        var route = service.evaluate(first, second)
                .orElseThrow();

        assertEquals(first.getId(), route.firstOrderId());
        assertEquals(second.getId(), route.secondOrderId());

        assertTrue(route.totalDistanceKm() > 0);
        assertTrue(route.additionalDelaySeconds() <= 300);
    }

    @Test
    void shouldRejectDistantDestinations() {

        Order first = createOrder(17.4950, 78.3250);
        Order second = createOrder(17.5500, 78.3800);

        assertFalse(service.isCompatible(first, second));
    }

    @Test
    void shouldRejectDifferentRestaurants() {

        Order first = createOrder(17.4950, 78.3250);
        Order second = createOrder(17.4970, 78.3270);

        second.setRestaurant(Restaurant.builder()
                .id(UUID.randomUUID())
                .latitude(17.4900)
                .longitude(78.3200)
                .build());

        assertFalse(service.isCompatible(first, second));
    }

    @Test
    void shouldRejectUnpaidOrder() {

        Order first = createOrder(17.4950, 78.3250);
        Order second = createOrder(17.4970, 78.3270);

        second.setPaidAt(null);

        assertFalse(service.isCompatible(first, second));
    }

    @Test
    void shouldRejectOrderAlreadyPickedUp() {

        Order first = createOrder(17.4950, 78.3250);
        Order second = createOrder(17.4970, 78.3270);

        second.setStatus(OrderStatus.PICKED_UP);

        assertFalse(service.isCompatible(first, second));
    }

    @Test
    void shouldRejectSameOrder() {

        Order order = createOrder(17.4950, 78.3250);

        assertFalse(service.isCompatible(order, order));
    }

    @Test
    void shouldRejectExcessiveDetourWithinDistanceLimit() {

        Order first = createOrder(17.4960, 78.3200);
        Order second = createOrder(17.4840, 78.3200);

        double betweenDrops =
                calculator.calculateRoadDistanceKm(
                        first.getDropLat(),
                        first.getDropLng(),
                        second.getDropLat(),
                        second.getDropLng()
                );

        assertTrue(betweenDrops < 2.0);

        assertFalse(service.isCompatible(first, second));
    }

    private Order createOrder(double latitude, double longitude) {

        return Order.builder()
                .id(UUID.randomUUID())
                .restaurant(restaurant)
                .status(OrderStatus.READY)
                .paidAt(Instant.now())
                .dropLat(latitude)
                .dropLng(longitude)
                .build();
    }
}
