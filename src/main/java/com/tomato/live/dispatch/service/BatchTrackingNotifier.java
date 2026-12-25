
package com.tomato.live.dispatch.service;

import com.tomato.live.common.event.OrderTrackingChangedEvent;
import com.tomato.live.order.enums.OrderStatus;
import com.tomato.live.order.repository.OrderRepository;

import lombok.RequiredArgsConstructor;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class BatchTrackingNotifier {

    private final OrderRepository orderRepository;

    private final ApplicationEventPublisher eventPublisher;

    @Transactional(propagation = Propagation.MANDATORY)
    public void notifyOrderChanged(
            UUID orderId,
            UUID riderId
    ) {

        Set<UUID> affectedOrderIds = new HashSet<>();

        affectedOrderIds.add(orderId);

        if (riderId != null) {

            affectedOrderIds.addAll(
                    orderRepository.findActiveOrderIdsByRiderId(
                            riderId,
                            List.of(
                                    OrderStatus.READY,
                                    OrderStatus.PICKED_UP
                            )
                    )
            );
        }

        for (UUID affectedOrderId : affectedOrderIds) {

            eventPublisher.publishEvent(
                    new OrderTrackingChangedEvent(
                            affectedOrderId
                    )
            );
        }
    }
}
