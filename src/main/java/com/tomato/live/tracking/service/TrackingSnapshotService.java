package com.tomato.live.tracking.service;

import com.tomato.live.common.exception.ResourceNotFoundException;
import com.tomato.live.location.dto.RiderLocation;
import com.tomato.live.location.service.LocationStore;
import com.tomato.live.order.entity.Order;
import com.tomato.live.order.enums.OrderStatus;
import com.tomato.live.order.repository.OrderRepository;
import com.tomato.live.tracking.dto.EtaEstimate;
import com.tomato.live.tracking.dto.TrackingSnapshot;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class TrackingSnapshotService {

    private final OrderRepository orderRepository;

    private final LocationStore locationStore;

    private final EtaService etaService;

    @Transactional(readOnly = true)
    public TrackingSnapshot getSnapshot(UUID orderId) {

        Order order = orderRepository.findById(orderId)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "ORDER_NOT_FOUND",
                                "Order not found"
                        )
                );

        return buildSnapshot(order);
    }

    @Transactional(readOnly = true)
    public List<UUID> getActiveOrderIdsForRider(
            UUID riderId
    ) {

        return orderRepository.findActiveOrderIdsByRiderId(
                riderId,
                List.of(
                        OrderStatus.READY,
                        OrderStatus.PICKED_UP
                )
        );
    }

    public TrackingSnapshot buildSnapshot(Order order) {

        UUID riderId = order.getRider() == null
                ? null
                : order.getRider().getId();

        boolean terminal =
                order.getStatus() == OrderStatus.DELIVERED
                        || order.getStatus() == OrderStatus.CANCELLED;

        // Retrieve the rider location only once.
        Optional<RiderLocation> riderLocation =
                riderId == null || terminal
                        ? Optional.empty()
                        : locationStore.getLocation(riderId);

        TrackingSnapshot.Position currentPosition =
                riderLocation.map(location ->
                        new TrackingSnapshot.Position(
                                location.lat(),
                                location.lng()
                        )
                ).orElse(null);

        // Reuse the same location for ETA calculation.
        EtaEstimate eta = etaService.calculateEta(
                order,
                riderLocation
        );

        return new TrackingSnapshot(
                order.getId(),
                order.getStatus().name(),
                riderId,
                currentPosition,

                new TrackingSnapshot.Position(
                        order.getRestaurant().getLatitude(),
                        order.getRestaurant().getLongitude()
                ),

                new TrackingSnapshot.Position(
                        order.getDropLat(),
                        order.getDropLng()
                ),

                eta.etaSeconds(),
                eta,
                order.getPromisedAt(),
                order.getPaidAt(),
                order.getUpdatedAt()
        );
    }
}