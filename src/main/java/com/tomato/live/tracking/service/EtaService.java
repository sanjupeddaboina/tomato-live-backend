
package com.tomato.live.tracking.service;

import com.tomato.live.common.service.TravelTimeCalculator;
import com.tomato.live.dispatch.service.BatchDeliveryService;
import com.tomato.live.location.dto.RiderLocation;
import com.tomato.live.location.service.LocationStore;
import com.tomato.live.order.entity.Order;
import com.tomato.live.order.enums.OrderStatus;
import com.tomato.live.tracking.dto.EtaEstimate;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class EtaService {

    private final TravelTimeCalculator travelTimeCalculator;

    private final LocationStore locationStore;

    private final BatchDeliveryService batchDeliveryService;

    /**
     * Calculates ETA when a caller has not already
     * retrieved the rider's location.
     */
    public EtaEstimate calculateEta(Order order) {

        Optional<RiderLocation> riderLocation =
                getRiderLocation(order);

        return calculateEta(order, riderLocation);
    }

    /**
     * Reuses an existing rider location to avoid
     * duplicate Redis reads.
     */
    public EtaEstimate calculateEta(
            Order order,
            Optional<RiderLocation> riderLocation
    ) {

        Instant now = Instant.now();

        if (order.getStatus() == OrderStatus.CANCELLED) {

            return unavailableEta();
        }

        if (order.getStatus() == OrderStatus.DELIVERED) {

            return new EtaEstimate(
                    0,
                    order.getUpdatedAt(),
                    0.0,
                    false,
                    0L
            );
        }

        // Ensure the supplied location belongs to
        // the rider currently assigned to this order.
        riderLocation = riderLocation.filter(location ->
                order.getRider() != null
                        && order.getRider().getId()
                        .equals(location.riderId())
        );

        double restaurantLat =
                order.getRestaurant().getLatitude();

        double restaurantLng =
                order.getRestaurant().getLongitude();

        double dropLat = order.getDropLat();

        double dropLng = order.getDropLng();

        double deliveryDistance =
                travelTimeCalculator.calculateRoadDistanceKm(
                        restaurantLat,
                        restaurantLng,
                        dropLat,
                        dropLng
                );

        double deliverySeconds =
                travelTimeCalculator.calculateTravelSeconds(
                        deliveryDistance
                );

        double remainingDistance = deliveryDistance;

        double etaSeconds;

        switch (order.getStatus()) {

            case PLACED -> {

                etaSeconds =
                        travelTimeCalculator.getPreparationSeconds()
                                + travelTimeCalculator.getAssignmentSeconds()
                                + deliverySeconds;
            }

            case ACCEPTED, READY -> {

                double preparationSeconds =
                        order.getStatus() == OrderStatus.READY
                                ? 0
                                : calculateRemainingPreparationSeconds(
                                order,
                                now
                        );

                if (riderLocation.isPresent()) {

                    RiderLocation location =
                            riderLocation.get();

                    if (order.getStatus() == OrderStatus.READY) {

                        // Includes restaurant pickup and,
                        // when applicable, the batch route.
                        remainingDistance =
                                batchDeliveryService
                                        .calculateRemainingDistance(
                                                order,
                                                location.lat(),
                                                location.lng()
                                        );

                        etaSeconds =
                                travelTimeCalculator
                                        .calculateTravelSeconds(
                                                remainingDistance
                                        );

                    } else {

                        // Preserve existing preparation
                        // and pickup ETA calculation.
                        double pickupDistance =
                                travelTimeCalculator
                                        .calculateRoadDistanceKm(
                                                location.lat(),
                                                location.lng(),
                                                restaurantLat,
                                                restaurantLng
                                        );

                        double pickupSeconds =
                                travelTimeCalculator
                                        .calculateTravelSeconds(
                                                pickupDistance
                                        );

                        remainingDistance += pickupDistance;

                        etaSeconds = Math.max(
                                preparationSeconds,
                                pickupSeconds
                        ) + deliverySeconds;
                    }

                } else if (order.getRider() != null) {

                    // A rider is assigned but has no fresh
                    // location. Do not invent a travel ETA.
                    return unavailableEta();

                } else {

                    // No rider has been assigned yet.
                    // Return a provisional estimate.
                    etaSeconds =
                            preparationSeconds
                                    + travelTimeCalculator.getAssignmentSeconds()
                                    + deliverySeconds;
                }
            }

            case PICKED_UP -> {

                if (riderLocation.isEmpty()) {

                    return unavailableEta();
                }

                RiderLocation location =
                        riderLocation.get();

                // Single order: rider to customer.
                // Batched orders: remaining shared route.
                remainingDistance =
                        batchDeliveryService
                                .calculateRemainingDistance(
                                        order,
                                        location.lat(),
                                        location.lng()
                                );

                etaSeconds =
                        travelTimeCalculator
                                .calculateTravelSeconds(
                                        remainingDistance
                                );
            }

            default -> throw new IllegalStateException(
                    "Unsupported order status: "
                            + order.getStatus()
            );
        }

        long exactEtaSeconds = Math.max(
                1L,
                (long) Math.ceil(etaSeconds)
        );

        int etaMinutes = Math.toIntExact(
                (exactEtaSeconds + 59L) / 60L
        );

        return new EtaEstimate(
                etaMinutes,
                now.plusSeconds(exactEtaSeconds),
                roundDistance(remainingDistance),
                riderLocation.isPresent(),
                exactEtaSeconds
        );
    }

    private Optional<RiderLocation> getRiderLocation(
            Order order
    ) {

        if (order.getRider() == null
                || order.getStatus() == OrderStatus.DELIVERED
                || order.getStatus() == OrderStatus.CANCELLED) {

            return Optional.empty();
        }

        return locationStore.getLocation(
                order.getRider().getId()
        );
    }

    private double calculateRemainingPreparationSeconds(
            Order order,
            Instant now
    ) {

        long elapsedSeconds = Math.max(
                0L,
                Duration.between(
                        order.getUpdatedAt(),
                        now
                ).getSeconds()
        );

        return Math.max(
                0L,
                travelTimeCalculator.getPreparationSeconds()
                        - elapsedSeconds
        );
    }

    private EtaEstimate unavailableEta() {

        return new EtaEstimate(
                null,
                null,
                null,
                false,
                null
        );
    }

    private double roundDistance(double distance) {

        return Math.round(distance * 100.0) / 100.0;
    }
}
