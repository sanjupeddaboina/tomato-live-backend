package com.tomato.live.dispatch.service;

import com.tomato.live.dispatch.entity.OutboxEvent;
import com.tomato.live.dispatch.enums.DispatchEventType;
import com.tomato.live.dispatch.repository.OutboxEventRepository;
import com.tomato.live.order.repository.OrderRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class OutboxService {

    private final OutboxEventRepository outboxEventRepository;

    private final OrderRepository orderRepository;

    @Transactional(propagation = Propagation.MANDATORY)
    public void enqueue(
            DispatchEventType eventType,
            UUID aggregateId
    ) {

        Objects.requireNonNull(eventType, "Event type is required");
        Objects.requireNonNull(aggregateId, "Aggregate ID is required");

        Instant now = orderRepository.getDatabaseTime();

        OutboxEvent event = OutboxEvent.builder()
                .eventType(eventType)
                .aggregateId(aggregateId)
                .createdAt(now)
                .availableAt(now)
                .attempts(0)
                .build();

        outboxEventRepository.save(event);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void enqueueDispatch(UUID orderId) {

        enqueue(
                DispatchEventType.DISPATCH_ORDER,
                orderId
        );
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void enqueueRetry(UUID orderId) {

        enqueue(
                DispatchEventType.RETRY_DISPATCH,
                orderId
        );
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void enqueueOfferExpiration(UUID offerId) {

        enqueue(
                DispatchEventType.EXPIRE_OFFER,
                offerId
        );
    }
}