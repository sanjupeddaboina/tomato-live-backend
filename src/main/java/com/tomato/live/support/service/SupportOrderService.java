package com.tomato.live.support.service;

import com.tomato.live.actor.enums.Role;
import com.tomato.live.auth.security.AuthenticatedActor;
import com.tomato.live.auth.security.AuthenticatedActorProvider;
import com.tomato.live.common.exception.ForbiddenException;
import com.tomato.live.common.exception.ResourceNotFoundException;
import com.tomato.live.order.entity.Order;
import com.tomato.live.order.entity.OrderEvent;
import com.tomato.live.order.repository.OrderEventRepository;
import com.tomato.live.order.repository.OrderRepository;
import com.tomato.live.support.dto.SupportDelayDetails;
import com.tomato.live.support.dto.SupportOrderDetails;
import com.tomato.live.support.dto.SupportOrderEvent;
import com.tomato.live.support.dto.SupportOrderSummary;
import com.tomato.live.support.dto.SupportOrderTimeline;
import com.tomato.live.tracking.dto.TrackingSnapshot;
import com.tomato.live.tracking.service.TrackingSnapshotService;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class SupportOrderService {

    private final OrderRepository orderRepository;

    private final OrderEventRepository orderEventRepository;

    private final AuthenticatedActorProvider actorProvider;

    private final TrackingSnapshotService trackingSnapshotService;

    private final DelayClassifier delayClassifier;

    @Transactional(readOnly = true)
    public List<SupportOrderSummary> listMyOrders() {

        AuthenticatedActor actor = requireCustomer();

        return orderRepository
                .findTop20ByCustomer_IdOrderByCreatedAtDescIdDesc(
                        actor.userId()
                )
                .stream()
                .map(this::buildSummary)
                .toList();
    }

    @Transactional(readOnly = true)
    public SupportOrderDetails getOrder(UUID orderId) {

        Order order = requireOwnedOrder(orderId);

        // Ownership is verified before retrieving tracking data.
        TrackingSnapshot snapshot =
                trackingSnapshotService.buildSnapshot(order);

        return new SupportOrderDetails(
                buildSummary(order),
                snapshot.riderId() != null,
                snapshot.riderLocation() != null,
                snapshot.etaSeconds(),
                order.getUpdatedAt()
        );
    }

    @Transactional(readOnly = true)
    public SupportOrderTimeline getOrderTimeline(UUID orderId) {

        // Verify ownership before retrieving historical events.
        Order order = requireOwnedOrder(orderId);

        List<SupportOrderEvent> events =
                orderEventRepository
                        .findByOrder_IdOrderByCreatedAtAsc(
                                order.getId()
                        )
                        .stream()
                        .map(this::buildEvent)
                        .toList();

        return new SupportOrderTimeline(
                order.getId(),
                order.getStatus().name(),
                order.getCreatedAt(),
                order.getPromisedAt(),
                order.getPaidAt(),
                order.getUpdatedAt(),
                events
        );
    }

    @Transactional(
            readOnly = true,
            isolation = Isolation.REPEATABLE_READ
    )
    public SupportDelayDetails getDelayReason(UUID orderId) {

        // Verify customer ownership before accessing order events.
        Order order = requireOwnedOrder(orderId);

        List<OrderEvent> events =
                orderEventRepository
                        .findByOrder_IdOrderByCreatedAtAsc(
                                order.getId()
                        );

        // Use PostgreSQL time as the evaluation timestamp.
        Instant now = orderRepository.getDatabaseTime();

        // Classify using verified order data and historical events.
        return delayClassifier.classify(
                order,
                events,
                now
        );
    }

    private SupportOrderSummary buildSummary(Order order) {

        return new SupportOrderSummary(
                order.getId(),
                order.getStatus().name(),
                order.getRestaurant().getName(),
                order.getTotal(),
                order.getCreatedAt(),
                order.getPromisedAt(),
                order.getPaidAt()
        );
    }

    private SupportOrderEvent buildEvent(OrderEvent event) {

        return new SupportOrderEvent(
                event.getEventType(),

                event.getFromStatus() == null
                        ? null
                        : event.getFromStatus().name(),

                event.getToStatus() == null
                        ? null
                        : event.getToStatus().name(),

                event.getCreatedAt()
        );
    }

    private Order requireOwnedOrder(UUID orderId) {

        AuthenticatedActor actor = requireCustomer();

        return orderRepository
                .findByIdAndCustomer_Id(
                        orderId,
                        actor.userId()
                )
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "ORDER_NOT_FOUND",
                                "Order not found"
                        )
                );
    }

    private AuthenticatedActor requireCustomer() {

        AuthenticatedActor actor =
                actorProvider.getCurrentActor();

        if (actor.role() != Role.CUSTOMER) {

            throw new ForbiddenException(
                    "AI support is available only to customers"
            );
        }

        return actor;
    }

    @Transactional(
            readOnly = true,
            isolation = Isolation.REPEATABLE_READ
    )
    public SupportSnapshot getSupportSnapshot(UUID orderId) {

        SupportOrderDetails details = getOrder(orderId);

        SupportDelayDetails delay = getDelayReason(orderId);

        return new SupportSnapshot(details, delay);
    }

    public record SupportSnapshot(
            SupportOrderDetails details,
            SupportDelayDetails delay
    ) {
    }
}