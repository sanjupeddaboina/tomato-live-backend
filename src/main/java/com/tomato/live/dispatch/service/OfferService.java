package com.tomato.live.dispatch.service;

import com.tomato.live.actor.enums.Role;
import com.tomato.live.actor.repository.RiderRepository;
import com.tomato.live.auth.security.AuthenticatedActor;
import com.tomato.live.auth.security.AuthenticatedActorProvider;
import com.tomato.live.common.exception.ConflictException;
import com.tomato.live.common.exception.ForbiddenException;
import com.tomato.live.common.exception.ResourceNotFoundException;
import com.tomato.live.dispatch.dto.OfferAcceptanceResponse;
import com.tomato.live.dispatch.dto.RiderOffersResponse;
import com.tomato.live.dispatch.entity.RiderOffer;
import com.tomato.live.dispatch.enums.OfferStatus;
import com.tomato.live.dispatch.repository.RiderOfferRepository;
import com.tomato.live.location.service.LocationStore;
import com.tomato.live.order.entity.Order;
import com.tomato.live.order.entity.OrderEvent;
import com.tomato.live.order.enums.OrderStatus;
import com.tomato.live.order.repository.OrderEventRepository;
import com.tomato.live.order.repository.OrderRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import com.tomato.live.common.event.OrderTrackingChangedEvent;
import org.springframework.context.ApplicationEventPublisher;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class OfferService {

    private final RiderOfferRepository riderOfferRepository;

    private final RiderRepository riderRepository;

    private final OrderRepository orderRepository;

    private final OrderEventRepository orderEventRepository;

    private final AuthenticatedActorProvider actorProvider;

    private final LocationStore locationStore;

    private final OutboxService outboxService;

    private final ApplicationEventPublisher eventPublisher;

    @Transactional(readOnly = true)
    public RiderOffersResponse getActiveOffers(UUID riderId) {

        requireRiderOwnership(riderId);

        List<RiderOffersResponse.Offer> offers =
                riderOfferRepository
                        .findActiveOffersByRiderId(riderId)
                        .stream()
                        .map(offer ->
                                new RiderOffersResponse.Offer(
                                        offer.getId(),
                                        offer.getOrder().getId()
                                )
                        )
                        .toList();

        return new RiderOffersResponse(offers);
    }

    @Transactional
    public OfferAcceptanceResponse acceptOffer(
            UUID riderId,
            UUID offerId
    ) {

        requireRiderOwnership(riderId);

        UUID orderId = riderOfferRepository
                .findOrderIdByOfferId(offerId)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "OFFER_NOT_FOUND",
                                "Rider offer was not found"
                        )
                );

        // Always lock the order before locking the offer.
        Order order = orderRepository
                .findByIdForUpdate(orderId)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "ORDER_NOT_FOUND",
                                "Order was not found"
                        )
                );

        RiderOffer offer = riderOfferRepository
                .findByIdForUpdate(offerId)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "OFFER_NOT_FOUND",
                                "Rider offer was not found"
                        )
                );

        if (!offer.getRider().getId().equals(riderId)) {

            throw new ForbiddenException(
                    "This offer belongs to another rider"
            );
        }

        // Safe retry of a previously accepted offer.
        if (offer.getStatus() == OfferStatus.ACCEPTED
                && order.getRider() != null
                && order.getRider().getId().equals(riderId)
                && order.getStatus() != OrderStatus.CANCELLED) {

            return acceptanceResponse(
                    offerId,
                    orderId,
                    riderId
            );
        }

        if (offer.getStatus() != OfferStatus.PENDING) {

            throw new ConflictException(
                    "OFFER_NOT_PENDING",
                    "Offer is no longer available"
            );
        }

        Instant now = orderRepository.getDatabaseTime();

        if (!offer.getExpiresAt().isAfter(now)) {

            throw new ConflictException(
                    "OFFER_EXPIRED",
                    "The rider offer has expired"
            );
        }

        if (order.getStatus() != OrderStatus.READY
                || order.getRider() != null
                || order.getPaidAt() == null) {

            throw new ConflictException(
                    "ORDER_NOT_ASSIGNABLE",
                    "Order is no longer available for assignment"
            );
        }

        if (!locationStore.isOnline(riderId)) {

            throw new ConflictException(
                    "RIDER_OFFLINE",
                    "Update your location before accepting an offer"
            );
        }

        // Atomic acceptance with database-clock validation.
        int accepted = riderOfferRepository.acceptPendingOffer(
                offerId,
                riderId
        );

        if (accepted != 1) {

            throw new ConflictException(
                    "OFFER_EXPIRED_OR_UNAVAILABLE",
                    "Offer can no longer be accepted"
            );
        }

        // Capacity was already reserved during offer creation.
        // Do not increment active_load again.
        order.setRider(offer.getRider());

        order.setNextDispatchAt(null);

        orderRepository.saveAndFlush(order);

        recordEvent(
                order,
                "RIDER_ASSIGNED",
                "Rider " + riderId
                        + " accepted offer " + offerId
        );

        log.debug(
                "Rider {} assigned to order {}",
                riderId,
                orderId
        );

        eventPublisher.publishEvent(
                new OrderTrackingChangedEvent(order.getId())
        );

        return acceptanceResponse(
                offerId,
                orderId,
                riderId
        );
    }

    @Transactional
    public void expireOffer(UUID offerId) {

        UUID orderId = riderOfferRepository
                .findOrderIdByOfferId(offerId)
                .orElse(null);

        if (orderId == null) {
            return;
        }

        Order order = orderRepository
                .findByIdForUpdate(orderId)
                .orElse(null);

        if (order == null) {
            return;
        }

        RiderOffer offer = riderOfferRepository
                .findByIdForUpdate(offerId)
                .orElse(null);

        if (offer == null
                || offer.getStatus() != OfferStatus.PENDING) {

            return;
        }

        int expired =
                riderOfferRepository.expirePendingOffer(
                        offerId
                );

        if (expired != 1) {
            return;
        }

        releaseCapacity(
                offer.getRider().getId()
        );

        recordEvent(
                order,
                "RIDER_OFFER_EXPIRED",
                "Rider offer " + offerId + " expired"
        );

        if (order.getStatus() == OrderStatus.READY
                && order.getRider() == null
                && order.getPaidAt() != null) {

            order.setNextDispatchAt(
                    orderRepository.getDatabaseTime()
            );

            orderRepository.save(order);

            // Immediately try the next eligible rider.
            outboxService.enqueueDispatch(orderId);
        }

        log.debug(
                "Expired rider offer {} for order {}",
                offerId,
                orderId
        );
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void cancelPendingOffer(Order order) {

        // The calling lifecycle service must hold
        // the pessimistic lock on this order.

        RiderOffer offer = riderOfferRepository
                .findByOrderAndStatusForUpdate(
                        order.getId(),
                        OfferStatus.PENDING
                )
                .orElse(null);

        if (offer == null) {
            return;
        }

        int cancelled =
                riderOfferRepository.cancelPendingOffer(
                        offer.getId()
                );

        if (cancelled != 1) {

            throw new IllegalStateException(
                    "Failed to cancel pending rider offer"
            );
        }

        releaseCapacity(
                offer.getRider().getId()
        );

        recordEvent(
                order,
                "RIDER_OFFER_CANCELLED",
                "Rider offer " + offer.getId()
                        + " was cancelled"
        );
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void releaseAssignedRiderCapacity(Order order) {

        // The calling lifecycle service must hold
        // the order lock and validate the transition.

        if (order.getRider() == null) {

            throw new IllegalStateException(
                    "Order has no assigned rider"
            );
        }

        releaseCapacity(
                order.getRider().getId()
        );
    }

    private void releaseCapacity(UUID riderId) {

        int released =
                riderRepository.releaseSlot(riderId);

        if (released != 1) {

            throw new IllegalStateException(
                    "Failed to release capacity for rider "
                            + riderId
            );
        }
    }

    private void requireRiderOwnership(UUID riderId) {

        AuthenticatedActor actor =
                actorProvider.getCurrentActor();

        if (actor.role() != Role.RIDER
                || !actor.actorId().equals(riderId)) {

            throw new ForbiddenException(
                    "You cannot access another rider's offers"
            );
        }
    }

    private OfferAcceptanceResponse acceptanceResponse(
            UUID offerId,
            UUID orderId,
            UUID riderId
    ) {

        return new OfferAcceptanceResponse(
                offerId,
                orderId,
                riderId,
                OfferStatus.ACCEPTED.name()
        );
    }

    private void recordEvent(
            Order order,
            String eventType,
            String description
    ) {

        OrderEvent event = OrderEvent.builder()
                .order(order)
                .eventType(eventType)
                .fromStatus(order.getStatus())
                .toStatus(order.getStatus())
                .description(description)
                .build();

        orderEventRepository.save(event);
    }
}