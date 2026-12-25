
package com.tomato.live.dispatch.service;

import com.tomato.live.actor.repository.RiderRepository;
import com.tomato.live.dispatch.entity.RiderOffer;
import com.tomato.live.dispatch.enums.OfferStatus;
import com.tomato.live.dispatch.repository.RiderOfferRepository;
import com.tomato.live.location.service.LocationStore;
import com.tomato.live.order.entity.Order;
import com.tomato.live.order.entity.OrderEvent;
import com.tomato.live.order.enums.OrderStatus;
import com.tomato.live.order.repository.OrderEventRepository;
import com.tomato.live.order.repository.OrderRepository;

import lombok.extern.slf4j.Slf4j;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Slf4j
@Service
public class DispatchService {

    private static final String NO_RIDER_AVAILABLE =
            "NO_RIDER_AVAILABLE";

    private static final String RIDER_BECAME_UNAVAILABLE =
            "RIDER_BECAME_UNAVAILABLE";

    private static final String DISPATCH_ROUND_EXHAUSTED =
            "DISPATCH_ROUND_EXHAUSTED";

    private static final long EVIDENCE_RECORDING_INTERVAL_SECONDS =
            30L;

    private final OrderRepository orderRepository;

    private final RiderRepository riderRepository;

    private final RiderOfferRepository riderOfferRepository;

    private final OrderEventRepository orderEventRepository;

    private final LocationStore locationStore;

    private final OutboxService outboxService;

    private final RiderBatchEligibilityService
            riderBatchEligibilityService;

    private final int offerTimeoutSeconds;

    private final int retryDelaySeconds;

    private final SurgeAssignmentService surgeAssignmentService;

    public DispatchService(
            OrderRepository orderRepository,
            RiderRepository riderRepository,
            RiderOfferRepository riderOfferRepository,
            OrderEventRepository orderEventRepository,
            LocationStore locationStore,
            OutboxService outboxService,
            RiderBatchEligibilityService riderBatchEligibilityService,
            SurgeAssignmentService surgeAssignmentService,
            @Value("${tomato.dispatch.offer-timeout-seconds:30}")
            int offerTimeoutSeconds,

            @Value("${tomato.dispatch.retry-delay-seconds:5}")
            int retryDelaySeconds
    ) {

        if (offerTimeoutSeconds <= 0
                || retryDelaySeconds <= 0) {

            throw new IllegalArgumentException(
                    "Dispatch timeouts must be positive"
            );
        }

        this.orderRepository = orderRepository;
        this.riderRepository = riderRepository;
        this.riderOfferRepository = riderOfferRepository;
        this.orderEventRepository = orderEventRepository;
        this.locationStore = locationStore;
        this.outboxService = outboxService;
        this.riderBatchEligibilityService =
                riderBatchEligibilityService;
        this.surgeAssignmentService = surgeAssignmentService;
        this.offerTimeoutSeconds = offerTimeoutSeconds;
        this.retryDelaySeconds = retryDelaySeconds;
    }

    @Transactional
    public void dispatchOrder(UUID orderId) {

        Order order = orderRepository
                .findByIdForUpdate(orderId)
                .orElse(null);

        if (order == null) {

            log.debug(
                    "Ignoring dispatch for unknown order: {}",
                    orderId
            );

            return;
        }

        if (!isDispatchable(order)) {
            return;
        }

        Instant now = orderRepository.getDatabaseTime();

        if (order.getNextDispatchAt() != null
                && order.getNextDispatchAt().isAfter(now)) {

            return;
        }

        if (riderOfferRepository.existsByOrder_IdAndStatus(
                orderId,
                OfferStatus.PENDING
        )) {

            return;
        }

        List<UUID> nearbyRiders =
                locationStore.findNearestOnlineRiders(
                        order.getRestaurant().getLatitude(),
                        order.getRestaurant().getLongitude()
                );

        nearbyRiders = surgeAssignmentService.prioritizeCandidates(
                order,
                nearbyRiders
        );

        Set<UUID> previouslyOfferedRiders =
                new HashSet<>(
                        riderOfferRepository.findOfferedRiderIds(
                                orderId,
                                order.getDispatchRound()
                        )
                );

        // Track why this dispatch attempt could not
        // successfully create a rider offer.
        boolean skippedPreviouslyOfferedRider = false;

        boolean encounteredUntriedRider = false;

        for (UUID riderId : nearbyRiders) {

            if (previouslyOfferedRiders.contains(riderId)) {

                skippedPreviouslyOfferedRider = true;

                continue;
            }

            encounteredUntriedRider = true;

            if (!locationStore.isOnline(riderId)) {
                continue;
            }

            // Lock the rider before checking capacity
            // and existing order compatibility.
            Optional<Integer> activeLoad =
                    riderRepository.lockAvailableRider(
                            riderId
                    );

            if (activeLoad.isEmpty()) {
                continue;
            }

            // Evaluate both assigned orders and pending
            // reservations while holding the rider lock.
            if (!riderBatchEligibilityService.canAssign(
                    riderId,
                    order,
                    activeLoad.get()
            )) {

                continue;
            }

            // Reserve capacity only after the rider
            // passes the batching eligibility checks.
            int reserved =
                    riderRepository.reserveSlot(riderId);

            if (reserved != 1) {
                continue;
            }

            // Recheck online status after reserving capacity.
            if (!locationStore.isOnline(riderId)) {

                int released =
                        riderRepository.releaseSlot(riderId);

                if (released != 1) {

                    throw new IllegalStateException(
                            "Failed to release reserved rider slot"
                    );
                }

                recordDispatchEvidence(
                        order,
                        RIDER_BECAME_UNAVAILABLE,
                        "Reserved rider became unavailable "
                                + "before offer creation"
                );

                scheduleRetry(order);

                return;
            }

            createOffer(order, riderId);

            return;
        }

        // Record the reason before scheduling another attempt.
        if (skippedPreviouslyOfferedRider
                && !encounteredUntriedRider) {

            recordDispatchEvidence(
                    order,
                    DISPATCH_ROUND_EXHAUSTED,
                    "Nearby riders have already been offered "
                            + "this order in the current round"
            );

        } else {

            recordDispatchEvidence(
                    order,
                    NO_RIDER_AVAILABLE,
                    "No eligible untried rider was available "
                            + "during this dispatch attempt"
            );
        }

        // Allow previously offered riders to become
        // eligible again in the next dispatch round.
        if (!previouslyOfferedRiders.isEmpty()) {

            order.setDispatchRound(
                    Math.incrementExact(
                            order.getDispatchRound()
                    )
            );
        }

        scheduleRetry(order);
    }

    private boolean isDispatchable(Order order) {

        return order.getStatus() == OrderStatus.READY
                && order.getPaidAt() != null
                && order.getRider() == null;
    }

    private void createOffer(
            Order order,
            UUID riderId
    ) {

        Instant now = orderRepository.getDatabaseTime();

        RiderOffer offer = RiderOffer.builder()
                .order(order)
                .rider(
                        riderRepository.getReferenceById(
                                riderId
                        )
                )
                .status(OfferStatus.PENDING)
                .dispatchRound(order.getDispatchRound())
                .createdAt(now)
                .expiresAt(
                        now.plusSeconds(offerTimeoutSeconds)
                )
                .build();

        RiderOffer savedOffer =
                riderOfferRepository.saveAndFlush(offer);

        order.setNextDispatchAt(null);

        orderRepository.save(order);

        recordDispatchEvent(
                order,
                "RIDER_OFFER_CREATED",
                "Offer " + savedOffer.getId()
                        + " created for rider " + riderId
        );

        outboxService.enqueueOfferExpiration(
                savedOffer.getId()
        );

        log.debug(
                "Created rider offer {} for order {} and rider {}",
                savedOffer.getId(),
                order.getId(),
                riderId
        );
    }

    private void scheduleRetry(Order order) {

        Instant now = orderRepository.getDatabaseTime();

        order.setNextDispatchAt(
                now.plusSeconds(retryDelaySeconds)
        );

        orderRepository.save(order);

        outboxService.enqueueRetry(order.getId());

        log.debug(
                "Dispatch retry scheduled for order {} at {}",
                order.getId(),
                order.getNextDispatchAt()
        );
    }

    private void recordDispatchEvidence(
            Order order,
            String eventType,
            String description
    ) {

        // The order is already pessimistically locked
        // by dispatchOrder().

        OrderEvent latestEvent =
                orderEventRepository
                        .findFirstByOrder_IdOrderByCreatedAtDescIdDesc(
                                order.getId()
                        )
                        .orElse(null);

        if (latestEvent != null
                && eventType.equals(latestEvent.getEventType())
                && latestEvent.getCreatedAt() != null) {

            Instant now = Instant.now();

            Instant nextEvidenceAt =
                    latestEvent.getCreatedAt()
                            .plusSeconds(
                                    EVIDENCE_RECORDING_INTERVAL_SECONDS
                            );

            // Suppress repeated identical evidence only
            // within the configured recording interval.
            if (now.isBefore(nextEvidenceAt)) {

                return;
            }
        }

        // Record the first observation, a changed reason,
        // or a repeated observation after the interval.
        recordDispatchEvent(
                order,
                eventType,
                description
        );
    }

    private void recordDispatchEvent(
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
