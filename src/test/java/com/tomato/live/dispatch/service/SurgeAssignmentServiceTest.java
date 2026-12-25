
package com.tomato.live.dispatch.service;

import com.tomato.live.actor.entity.Restaurant;
import com.tomato.live.actor.repository.RiderRepository;
import com.tomato.live.actor.repository.RiderRepository.RiderCapacityView;
import com.tomato.live.order.entity.Order;
import com.tomato.live.order.repository.OrderRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SurgeAssignmentServiceTest {

    private final OrderRepository orderRepository =
            mock(OrderRepository.class);

    private final RiderRepository riderRepository =
            mock(RiderRepository.class);

    private final SurgeAssignmentService service =
            new SurgeAssignmentService(
                    orderRepository,
                    riderRepository,
                    true,
                    1.0,
                    5.0
            );

    private final UUID nearestRider = UUID.randomUUID();
    private final UUID batchingRider = UUID.randomUUID();
    private final UUID thirdRider = UUID.randomUUID();

    private final List<UUID> candidates = List.of(
            nearestRider,
            batchingRider,
            thirdRider
    );

    private Order order;

    @BeforeEach
    void setUp() {

        Restaurant restaurant = Restaurant.builder()
                .id(UUID.randomUUID())
                .latitude(17.4900)
                .longitude(78.3200)
                .build();

        order = Order.builder()
                .id(UUID.randomUUID())
                .restaurant(restaurant)
                .build();

        RiderCapacityView nearestCapacity =
                capacityView(nearestRider, 2, 0);

        RiderCapacityView batchingCapacity =
                capacityView(batchingRider, 2, 1);

        RiderCapacityView thirdCapacity =
                capacityView(thirdRider, 2, 0);

        List<RiderCapacityView> availableCapacity = List.of(
                nearestCapacity,
                batchingCapacity,
                thirdCapacity
        );

        when(riderRepository.findAvailableCapacity(candidates))
                .thenReturn(availableCapacity);
    }

    @Test
    void shouldPreserveNearestFirstDuringNormalDemand() {

        setWaitingOrders(2);

        assertEquals(
                candidates,
                service.prioritizeCandidates(order, candidates)
        );
    }

    @Test
    void shouldPrioritizeBatchingDuringSurge() {

        setWaitingOrders(10);

        assertEquals(
                List.of(batchingRider, nearestRider, thirdRider),
                service.prioritizeCandidates(order, candidates)
        );
    }

    @Test
    void shouldActivateSurgeAtConfiguredThreshold() {

        // Available slots = 2 + 1 + 2 = 5.
        // Demand / capacity = 5 / 5 = 1.0.
        setWaitingOrders(5);

        assertEquals(
                batchingRider,
                service.prioritizeCandidates(order, candidates)
                        .get(0)
        );
    }

    @Test
    void shouldPreserveOrderWhenSurgeDisabled() {

        SurgeAssignmentService disabledService =
                new SurgeAssignmentService(
                        orderRepository,
                        riderRepository,
                        false,
                        1.0,
                        5.0
                );

        assertEquals(
                candidates,
                disabledService.prioritizeCandidates(
                        order, candidates
                )
        );

        verifyNoInteractions(orderRepository, riderRepository);
    }

    @Test
    void shouldHandleEmptyCandidateList() {

        assertTrue(
                service.prioritizeCandidates(order, List.of())
                        .isEmpty()
        );

        verifyNoInteractions(orderRepository, riderRepository);
    }

    @Test
    void shouldRetainCandidatesWhenCapacitySnapshotIsEmpty() {

        when(riderRepository.findAvailableCapacity(candidates))
                .thenReturn(List.of());

        assertEquals(
                candidates,
                service.prioritizeCandidates(order, candidates)
        );

        verifyNoInteractions(orderRepository);
    }

    private void setWaitingOrders(long waitingOrders) {

        when(orderRepository.countLocalWaitingOrders(
                17.4900,
                78.3200,
                5.0
        )).thenReturn(waitingOrders);
    }

    private RiderCapacityView capacityView(
            UUID riderId,
            int capacity,
            int activeLoad
    ) {

        RiderCapacityView view =
                mock(RiderCapacityView.class);

        when(view.getRiderId()).thenReturn(riderId);
        when(view.getCapacity()).thenReturn(capacity);
        when(view.getActiveLoad()).thenReturn(activeLoad);

        return view;
    }
}
