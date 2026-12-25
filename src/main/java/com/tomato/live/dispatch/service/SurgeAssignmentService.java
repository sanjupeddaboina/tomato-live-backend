
package com.tomato.live.dispatch.service;

import com.tomato.live.actor.repository.RiderRepository;
import com.tomato.live.actor.repository.RiderRepository.RiderCapacityView;
import com.tomato.live.order.entity.Order;
import com.tomato.live.order.repository.OrderRepository;

import lombok.extern.slf4j.Slf4j;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Service
public class SurgeAssignmentService {

    private static final int MAX_BATCH_SIZE = 2;

    private final OrderRepository orderRepository;

    private final RiderRepository riderRepository;

    private final boolean enabled;

    private final double demandCapacityRatio;

    private final double searchRadiusKm;

    public SurgeAssignmentService(
            OrderRepository orderRepository,
            RiderRepository riderRepository,
            @Value("${tomato.dispatch.surge.enabled:true}")
            boolean enabled,
            @Value("${tomato.dispatch.surge.demand-capacity-ratio:1.0}")
            double demandCapacityRatio,
            @Value("${tomato.dispatch.search-radius-km:5.0}")
            double searchRadiusKm
    ) {

        if (!Double.isFinite(demandCapacityRatio)
                || demandCapacityRatio <= 0) {

            throw new IllegalArgumentException(
                    "Surge demand-capacity ratio must be positive"
            );
        }

        if (!Double.isFinite(searchRadiusKm)
                || searchRadiusKm <= 0) {

            throw new IllegalArgumentException(
                    "Dispatch search radius must be positive"
            );
        }

        this.orderRepository = orderRepository;
        this.riderRepository = riderRepository;
        this.enabled = enabled;
        this.demandCapacityRatio = demandCapacityRatio;
        this.searchRadiusKm = searchRadiusKm;
    }

    /**
     * Receives nearby online rider IDs in nearest-first order.
     *
     * During normal demand, preserves nearest-first ordering.
     * During surge, prioritizes partially occupied riders
     * that have remaining capacity.
     *
     * DispatchService remains responsible for validating
     * batch compatibility and reserving capacity atomically.
     */
    public List<UUID> prioritizeCandidates(
            Order order,
            List<UUID> nearbyRiderIds
    ) {

        if (!enabled || nearbyRiderIds.isEmpty()) {

            return nearbyRiderIds;
        }

        List<RiderCapacityView> capacityViews =
                riderRepository.findAvailableCapacity(
                        nearbyRiderIds
                );

        if (capacityViews.isEmpty()) {

            return nearbyRiderIds;
        }

        Map<UUID, RiderCapacityView> capacityByRider =
                new HashMap<>();

        long availableCapacity = 0;

        for (RiderCapacityView rider : capacityViews) {

            int effectiveCapacity = Math.min(
                    rider.getCapacity(),
                    MAX_BATCH_SIZE
            );

            int freeSlots = Math.max(
                    0,
                    effectiveCapacity - rider.getActiveLoad()
            );

            availableCapacity += freeSlots;

            capacityByRider.put(
                    rider.getRiderId(),
                    rider
            );
        }

        if (availableCapacity == 0) {

            return nearbyRiderIds;
        }

        long waitingOrders =
                orderRepository.countLocalWaitingOrders(
                        order.getRestaurant().getLatitude(),
                        order.getRestaurant().getLongitude(),
                        searchRadiusKm
                );

        double currentRatio =
                (double) waitingOrders / availableCapacity;

        if (currentRatio < demandCapacityRatio) {

            // Normal demand: preserve nearest-first ordering.
            return nearbyRiderIds;
        }

        List<UUID> prioritizedRiders =
                new ArrayList<>(nearbyRiderIds);

        // Java's stable sort preserves nearest-first ordering
        // among riders with the same priority.
        prioritizedRiders.sort(
                (first, second) -> Integer.compare(
                        getPriority(
                                first,
                                capacityByRider
                        ),
                        getPriority(
                                second,
                                capacityByRider
                        )
                )
        );

        log.debug(
                "Surge assignment active: orderId={}, "
                        + "waitingOrders={}, availableCapacity={}, "
                        + "demandRatio={}",
                order.getId(),
                waitingOrders,
                availableCapacity,
                currentRatio
        );

        return prioritizedRiders;
    }

    private int getPriority(
            UUID riderId,
            Map<UUID, RiderCapacityView> capacityByRider
    ) {

        RiderCapacityView rider =
                capacityByRider.get(riderId);

        if (rider == null) {

            // No available capacity in the current snapshot.
            // Keep the candidate as a fallback because its
            // capacity may change before dispatch locks it.
            return 2;
        }

        if (rider.getActiveLoad() == 1
                && rider.getCapacity() >= MAX_BATCH_SIZE) {

            // Potential batching candidate.
            return 0;
        }

        if (rider.getActiveLoad() == 0) {

            return 1;
        }

        return 2;
    }
}
