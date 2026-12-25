
package com.tomato.live.order.service;

import com.tomato.live.actor.entity.User;
import com.tomato.live.actor.enums.Role;
import com.tomato.live.actor.repository.RiderRepository;
import com.tomato.live.actor.repository.UserRepository;
import com.tomato.live.auth.security.AuthenticatedActor;
import com.tomato.live.auth.security.AuthenticatedActorProvider;
import com.tomato.live.common.exception.ConflictException;
import com.tomato.live.common.exception.ForbiddenException;
import com.tomato.live.common.exception.ResourceNotFoundException;
import com.tomato.live.dispatch.service.OfferService;
import com.tomato.live.dispatch.service.OutboxService;
import com.tomato.live.order.dto.OrderResponse;
import com.tomato.live.order.dto.UpdateOrderStatusRequest;
import com.tomato.live.order.entity.Order;
import com.tomato.live.order.entity.OrderEvent;
import com.tomato.live.order.enums.OrderStatus;
import com.tomato.live.order.repository.OrderEventRepository;
import com.tomato.live.order.repository.OrderItemRepository;
import com.tomato.live.order.repository.OrderRepository;
import com.tomato.live.dispatch.service.BatchDeliveryService;
import com.tomato.live.dispatch.service.BatchTrackingNotifier;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class OrderLifecycleService {

    private final OrderRepository orderRepository;

    private final OrderItemRepository orderItemRepository;

    private final OrderEventRepository orderEventRepository;

    private final UserRepository userRepository;

    private final RiderRepository riderRepository;

    private final AuthenticatedActorProvider actorProvider;

    private final OrderAuthorizationService authorizationService;

    private final OrderMapper orderMapper;

    private final OfferService offerService;

    private final OutboxService outboxService;

    private final BatchTrackingNotifier batchTrackingNotifier;

    private final BatchDeliveryService batchDeliveryService;

    @Transactional(readOnly = true)
    public OrderResponse getOrder(UUID orderId) {

        AuthenticatedActor actor =
                actorProvider.getCurrentActor();

        Order order = orderRepository.findById(orderId)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "ORDER_NOT_FOUND",
                                "Order was not found"
                        )
                );

        authorizationService.requireOrderAccess(
                order,
                actor
        );

        return buildResponse(order);
    }

    @Transactional
    public OrderResponse updateStatus(
            UUID orderId,
            UpdateOrderStatusRequest request
    ) {

        AuthenticatedActor actor =
                actorProvider.getCurrentActor();

        // Always acquire the order lock first.
        Order order = orderRepository
                .findByIdForUpdate(orderId)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "ORDER_NOT_FOUND",
                                "Order was not found"
                        )
                );

        authorizationService.requireOrderAccess(
                order,
                actor
        );

        OrderStatus currentStatus = order.getStatus();

        OrderStatus targetStatus = request.status();

        validateActorPermission(
                order,
                actor,
                targetStatus
        );

        // Safe retry of an already completed transition.
        if (currentStatus == targetStatus) {

            return buildResponse(order);
        }

        validateTransition(
                order,
                actor,
                targetStatus
        );

        User actorUser = userRepository
                .findById(actor.userId())
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "ACTOR_NOT_FOUND",
                                "Authenticated account was not found"
                        )
                );

        // Coordinate pickup with concurrent dispatch
        // and offer acceptance.
        if (targetStatus == OrderStatus.PICKED_UP) {

            lockAssignedRider(order);
        }

        // Cancel pending offers and release reserved
        // or assigned capacity before cancellation.
        if (targetStatus == OrderStatus.CANCELLED) {

            offerService.cancelPendingOffer(order);

            if (order.getRider() != null) {

                offerService.releaseAssignedRiderCapacity(
                        order
                );
            }

            order.setNextDispatchAt(null);
        }

        // Release assigned rider capacity after delivery.
        // OfferService acquires the rider lock.
        if (targetStatus == OrderStatus.DELIVERED) {

            lockAssignedRider(order);

            batchDeliveryService.validateDelivery(order);

            offerService.releaseAssignedRiderCapacity(order);

            order.setNextDispatchAt(null);
        }

        order.setStatus(targetStatus);

        // Paid cancelled orders require a refund.
        if (targetStatus == OrderStatus.CANCELLED
                && order.getPaidAt() != null) {

            order.setRefundRequired(true);
        }

        // Make READY orders immediately eligible
        // for asynchronous rider dispatch.
        if (targetStatus == OrderStatus.READY) {

            order.setNextDispatchAt(
                    orderRepository.getDatabaseTime()
            );
        }

        // Flush so the updated timestamp is available.
        orderRepository.saveAndFlush(order);

        // Save the dispatch event in the same transaction
        // as the READY status transition.
        if (targetStatus == OrderStatus.READY) {

            outboxService.enqueueDispatch(
                    order.getId()
            );
        }

        recordStatusEvent(
                order,
                actorUser,
                currentStatus,
                targetStatus,
                request.reason()
        );

        batchTrackingNotifier.notifyOrderChanged(
                order.getId(),
                order.getRider() == null
                        ? null
                        : order.getRider().getId()
        );

        return buildResponse(order);
    }

    private void lockAssignedRider(Order order) {

        if (order.getRider() == null) {

            throw new ConflictException(
                    "RIDER_NOT_ASSIGNED",
                    "Order has no assigned rider"
            );
        }

        UUID riderId = order.getRider().getId();

        int activeLoad = riderRepository
                .lockRider(riderId)
                .orElseThrow(() ->
                        new IllegalStateException(
                                "Assigned rider was not found: "
                                        + riderId
                        )
                );

        if (activeLoad <= 0) {

            throw new IllegalStateException(
                    "Assigned order has no reserved capacity "
                            + "for rider " + riderId
            );
        }
    }

    private void validateActorPermission(
            Order order,
            AuthenticatedActor actor,
            OrderStatus targetStatus
    ) {

        switch (targetStatus) {

            case ACCEPTED, READY ->
                    authorizationService.requireRestaurant(
                            order,
                            actor
                    );

            case PICKED_UP, DELIVERED ->
                    authorizationService.requireAssignedRider(
                            order,
                            actor
                    );

            case CANCELLED ->
                    authorizationService
                            .requireCancellationPermission(
                                    order,
                                    actor
                            );

            case PLACED ->
                    throw new ForbiddenException(
                            "PLACED status is assigned "
                                    + "during order creation"
                    );
        }
    }

    private void validateTransition(
            Order order,
            AuthenticatedActor actor,
            OrderStatus targetStatus
    ) {

        OrderStatus currentStatus = order.getStatus();

        if (currentStatus == OrderStatus.DELIVERED
                || currentStatus == OrderStatus.CANCELLED) {

            throw new ConflictException(
                    "ORDER_TERMINAL_STATE",
                    "A delivered or cancelled order "
                            + "cannot be modified"
            );
        }

        switch (targetStatus) {

            case ACCEPTED -> {

                requireCurrentStatus(
                        currentStatus,
                        OrderStatus.PLACED,
                        targetStatus
                );

                if (order.getPaidAt() == null) {

                    throw new ConflictException(
                            "PAYMENT_REQUIRED",
                            "Order cannot be accepted "
                                    + "before successful payment"
                    );
                }
            }

            case READY ->
                    requireCurrentStatus(
                            currentStatus,
                            OrderStatus.ACCEPTED,
                            targetStatus
                    );

            case PICKED_UP ->
                    requireCurrentStatus(
                            currentStatus,
                            OrderStatus.READY,
                            targetStatus
                    );

            case DELIVERED ->
                    requireCurrentStatus(
                            currentStatus,
                            OrderStatus.PICKED_UP,
                            targetStatus
                    );

            case CANCELLED ->
                    validateCancellation(
                            order,
                            actor
                    );

            case PLACED ->
                    throw new ConflictException(
                            "INVALID_ORDER_TRANSITION",
                            "Order cannot return to PLACED"
                    );
        }
    }

    private void validateCancellation(
            Order order,
            AuthenticatedActor actor
    ) {

        OrderStatus status = order.getStatus();

        if (status == OrderStatus.PLACED
                || status == OrderStatus.ACCEPTED) {

            return;
        }

        // Only an administrator can cancel a READY order.
        // Pending offers and assigned rider capacity
        // are handled atomically in updateStatus().
        if (status == OrderStatus.READY
                && actor.role() == Role.ADMIN) {

            return;
        }

        throw new ConflictException(
                "ORDER_CANCELLATION_NOT_ALLOWED",
                "Order cannot be cancelled "
                        + "from status " + status
        );
    }

    private void requireCurrentStatus(
            OrderStatus actual,
            OrderStatus expected,
            OrderStatus target
    ) {

        if (actual != expected) {

            throw new ConflictException(
                    "INVALID_ORDER_TRANSITION",
                    "Cannot change order status from "
                            + actual + " to " + target
            );
        }
    }

    private void recordStatusEvent(
            Order order,
            User actor,
            OrderStatus previousStatus,
            OrderStatus newStatus,
            String reason
    ) {

        String description =
                "Order status changed from "
                        + previousStatus
                        + " to "
                        + newStatus;

        if (reason != null && !reason.isBlank()) {

            description += ". Reason: " + reason.trim();
        }

        OrderEvent event = OrderEvent.builder()
                .order(order)
                .eventType("ORDER_STATUS_CHANGED")
                .fromStatus(previousStatus)
                .toStatus(newStatus)
                .actor(actor)
                .description(description)
                .build();

        orderEventRepository.save(event);
    }

    private OrderResponse buildResponse(Order order) {

        return orderMapper.toResponse(
                order,
                orderItemRepository.findByOrder_Id(
                        order.getId()
                )
        );
    }
}
