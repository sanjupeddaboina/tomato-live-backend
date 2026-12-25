
package com.tomato.live.dispatch.service;

import com.tomato.live.dispatch.entity.RiderOffer;
import com.tomato.live.dispatch.enums.OfferStatus;
import com.tomato.live.dispatch.repository.RiderOfferRepository;
import com.tomato.live.order.entity.Order;
import com.tomato.live.order.enums.OrderStatus;
import com.tomato.live.order.repository.OrderRepository;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class RiderBatchEligibilityService {

    private final OrderRepository orderRepository;

    private final RiderOfferRepository riderOfferRepository;

    private final BatchCompatibilityService
            batchCompatibilityService;

    @Transactional(propagation = Propagation.MANDATORY)
    public boolean canAssign(
            UUID riderId,
            Order incomingOrder,
            int activeLoad
    ) {

        if (incomingOrder == null
                || incomingOrder.getStatus() != OrderStatus.READY
                || incomingOrder.getPaidAt() == null
                || incomingOrder.getRider() != null) {

            return false;
        }

        if (activeLoad < 0 || activeLoad >= 2) {

            return false;
        }

        Map<UUID, Order> existingOrders = new HashMap<>();

        List<Order> assignedOrders =
                orderRepository.findByRider_IdAndStatusIn(
                        riderId,
                        List.of(
                                OrderStatus.READY,
                                OrderStatus.PICKED_UP
                        )
                );

        for (Order order : assignedOrders) {

            existingOrders.put(
                    order.getId(),
                    order
            );
        }

        List<RiderOffer> reservedOffers =
                riderOfferRepository.findReservedOffers(
                        riderId,
                        OfferStatus.PENDING
                );

        for (RiderOffer offer : reservedOffers) {

            Order order = offer.getOrder();

            existingOrders.put(
                    order.getId(),
                    order
            );
        }

        // Reject inconsistent capacity information.
        if (existingOrders.size() != activeLoad) {

            return false;
        }

        if (existingOrders.containsKey(
                incomingOrder.getId()
        )) {

            return false;
        }

        // Rider has no assigned or reserved orders.
        if (existingOrders.isEmpty()) {

            return true;
        }

        // Only two orders may share one batch.
        if (existingOrders.size() != 1) {

            return false;
        }

        Order existingOrder =
                existingOrders.values()
                        .iterator()
                        .next();

        // Do not introduce a new pickup after
        // the rider has already collected an order.
        if (existingOrder.getStatus()
                != OrderStatus.READY) {

            return false;
        }

        return batchCompatibilityService.isCompatible(
                existingOrder,
                incomingOrder
        );
    }
}
