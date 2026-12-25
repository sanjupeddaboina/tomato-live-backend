
package com.tomato.live.dispatch.service;

import com.tomato.live.common.service.TravelTimeCalculator;
import com.tomato.live.order.entity.Order;
import com.tomato.live.order.enums.OrderStatus;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.Optional;
import java.util.UUID;

@Service
public class BatchCompatibilityService {

    private final TravelTimeCalculator travelTimeCalculator;

    private final double maxDropDistanceKm;

    private final int maxAdditionalDelaySeconds;

    public BatchCompatibilityService(
            TravelTimeCalculator travelTimeCalculator,

            @Value("${tomato.dispatch.batching.max-drop-distance-km:2.0}")
            double maxDropDistanceKm,

            @Value("${tomato.dispatch.batching.max-additional-delay-seconds:300}")
            int maxAdditionalDelaySeconds
    ) {

        if (!Double.isFinite(maxDropDistanceKm)
                || maxDropDistanceKm <= 0
                || maxAdditionalDelaySeconds < 0) {

            throw new IllegalArgumentException(
                    "Invalid batching configuration"
            );
        }

        this.travelTimeCalculator = travelTimeCalculator;
        this.maxDropDistanceKm = maxDropDistanceKm;
        this.maxAdditionalDelaySeconds =
                maxAdditionalDelaySeconds;
    }

    public Optional<BatchRoute> evaluate(
            Order first,
            Order second
    ) {

        if (!isEligible(first)
                || !isEligible(second)) {

            return Optional.empty();
        }

        if (first.getId().equals(second.getId())) {

            return Optional.empty();
        }

        if (!first.getRestaurant().getId().equals(
                second.getRestaurant().getId()
        )) {

            return Optional.empty();
        }

        double restaurantLat =
                first.getRestaurant().getLatitude();

        double restaurantLng =
                first.getRestaurant().getLongitude();

        double firstDistance =
                travelTimeCalculator.calculateRoadDistanceKm(
                        restaurantLat,
                        restaurantLng,
                        first.getDropLat(),
                        first.getDropLng()
                );

        double secondDistance =
                travelTimeCalculator.calculateRoadDistanceKm(
                        restaurantLat,
                        restaurantLng,
                        second.getDropLat(),
                        second.getDropLng()
                );

        double betweenDrops =
                travelTimeCalculator.calculateRoadDistanceKm(
                        first.getDropLat(),
                        first.getDropLng(),
                        second.getDropLat(),
                        second.getDropLng()
                );

        if (betweenDrops > maxDropDistanceKm) {

            return Optional.empty();
        }

        Optional<BatchRoute> firstRoute =
                evaluateRoute(
                        first,
                        second,
                        firstDistance,
                        secondDistance,
                        betweenDrops
                );

        Optional<BatchRoute> secondRoute =
                evaluateRoute(
                        second,
                        first,
                        secondDistance,
                        firstDistance,
                        betweenDrops
                );

        if (firstRoute.isEmpty()) {

            return secondRoute;
        }

        if (secondRoute.isEmpty()) {

            return firstRoute;
        }

        return firstRoute.get().totalDistanceKm()
                <= secondRoute.get().totalDistanceKm()
                ? firstRoute
                : secondRoute;
    }

    public boolean isCompatible(
            Order first,
            Order second
    ) {

        return evaluate(first, second).isPresent();
    }

    private boolean isEligible(Order order) {

        return order != null
                && order.getId() != null
                && order.getRestaurant() != null
                && order.getRestaurant().getId() != null
                && order.getStatus() == OrderStatus.READY
                && order.getPaidAt() != null;
    }

    private Optional<BatchRoute> evaluateRoute(
            Order firstDelivery,
            Order secondDelivery,
            double firstDistance,
            double secondDistance,
            double betweenDrops
    ) {

        double totalDistance =
                firstDistance + betweenDrops;

        double directSecondDeliverySeconds =
                travelTimeCalculator.calculateTravelSeconds(
                        secondDistance
                );

        double batchedSecondDeliverySeconds =
                travelTimeCalculator.calculateTravelSeconds(
                        totalDistance
                );

        long additionalDelaySeconds =
                (long) Math.ceil(
                        Math.max(
                                0.0,
                                batchedSecondDeliverySeconds
                                        - directSecondDeliverySeconds
                        )
                );

        if (additionalDelaySeconds
                > maxAdditionalDelaySeconds) {

            return Optional.empty();
        }

        return Optional.of(
                new BatchRoute(
                        firstDelivery.getId(),
                        secondDelivery.getId(),
                        totalDistance,
                        additionalDelaySeconds
                )
        );
    }

    public record BatchRoute(
            UUID firstOrderId,
            UUID secondOrderId,
            double totalDistanceKm,
            long additionalDelaySeconds
    ) {
    }
}
