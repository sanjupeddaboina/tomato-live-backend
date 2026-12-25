
package com.tomato.live.dispatch.service;

import com.tomato.live.common.exception.ConflictException;
import com.tomato.live.common.service.TravelTimeCalculator;
import com.tomato.live.order.entity.Order;
import com.tomato.live.order.enums.OrderStatus;
import com.tomato.live.order.repository.OrderRepository;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class BatchDeliveryService {

    private final OrderRepository orderRepository;

    private final TravelTimeCalculator travelTimeCalculator;

    public List<Order> getActiveOrders(Order order) {

        if (order.getRider() == null) {
            return List.of();
        }

        return orderRepository.findByRider_IdAndStatusIn(
                order.getRider().getId(),
                List.of(
                        OrderStatus.READY,
                        OrderStatus.PICKED_UP
                )
        );
    }

    public Optional<Order> getBatchPartner(Order order) {

        List<Order> activeOrders = getActiveOrders(order);

        if (activeOrders.size() != 2) {
            return Optional.empty();
        }

        return activeOrders.stream()
                .filter(other ->
                        !other.getId().equals(order.getId())
                )
                .filter(other ->
                        other.getRestaurant().getId().equals(
                                order.getRestaurant().getId()
                        )
                )
                .findFirst();
    }

    public Order getFirstDelivery(
            Order first,
            Order second
    ) {

        Comparator<Order> comparator =
                Comparator.comparingDouble(
                        this::getDirectDeliveryDistance
                );

        // Deterministic ordering when distances are equal.
        comparator = comparator.thenComparing(Order::getId);

        return comparator.compare(first, second) <= 0
                ? first
                : second;
    }

    public void validateDelivery(Order order) {

        Optional<Order> partnerOptional =
                getBatchPartner(order);

        if (partnerOptional.isEmpty()) {
            return;
        }

        Order partner = partnerOptional.get();

        if (partner.getStatus() == OrderStatus.READY) {

            throw new ConflictException(
                    "BATCH_PICKUP_INCOMPLETE",
                    "Pick up both assigned orders "
                            + "before starting batch delivery"
            );
        }

        Order firstDelivery =
                getFirstDelivery(order, partner);

        if (!firstDelivery.getId().equals(order.getId())) {

            throw new ConflictException(
                    "BATCH_DELIVERY_SEQUENCE",
                    "Complete the first scheduled "
                            + "delivery before this order"
            );
        }
    }

    public double calculateRemainingDistance(
            Order order,
            double riderLat,
            double riderLng
    ) {

        double directDistance =
                travelTimeCalculator.calculateRoadDistanceKm(
                        riderLat,
                        riderLng,
                        order.getDropLat(),
                        order.getDropLng()
                );

        Optional<Order> partnerOptional =
                getBatchPartner(order);

        if (partnerOptional.isEmpty()) {

            if (order.getStatus() == OrderStatus.READY) {

                double restaurantLat =
                        order.getRestaurant().getLatitude();

                double restaurantLng =
                        order.getRestaurant().getLongitude();

                double pickupDistance =
                        travelTimeCalculator.calculateRoadDistanceKm(
                                riderLat,
                                riderLng,
                                restaurantLat,
                                restaurantLng
                        );

                double deliveryDistance =
                        getDirectDeliveryDistance(order);

                return pickupDistance + deliveryDistance;
            }

            return directDistance;
        }

        Order partner = partnerOptional.get();

        Order firstDelivery =
                getFirstDelivery(order, partner);

        double remainingDistance = 0.0;

        double startLat = riderLat;
        double startLng = riderLng;

        // If either order is still READY,
        // include the remaining restaurant pickup.
        if (order.getStatus() == OrderStatus.READY
                || partner.getStatus() == OrderStatus.READY) {

            double restaurantLat =
                    order.getRestaurant().getLatitude();

            double restaurantLng =
                    order.getRestaurant().getLongitude();

            remainingDistance +=
                    travelTimeCalculator.calculateRoadDistanceKm(
                            startLat,
                            startLng,
                            restaurantLat,
                            restaurantLng
                    );

            startLat = restaurantLat;
            startLng = restaurantLng;
        }

        // Include the first delivery destination.
        remainingDistance +=
                travelTimeCalculator.calculateRoadDistanceKm(
                        startLat,
                        startLng,
                        firstDelivery.getDropLat(),
                        firstDelivery.getDropLng()
                );

        // For the second order, include travel
        // between both customer destinations.
        if (!firstDelivery.getId().equals(order.getId())) {

            remainingDistance +=
                    travelTimeCalculator.calculateRoadDistanceKm(
                            firstDelivery.getDropLat(),
                            firstDelivery.getDropLng(),
                            order.getDropLat(),
                            order.getDropLng()
                    );
        }

        return remainingDistance;
    }

    private double getDirectDeliveryDistance(Order order) {

        return travelTimeCalculator.calculateRoadDistanceKm(
                order.getRestaurant().getLatitude(),
                order.getRestaurant().getLongitude(),
                order.getDropLat(),
                order.getDropLng()
        );
    }
}
