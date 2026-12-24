package com.tomato.live.support.service;

import com.tomato.live.common.service.TravelTimeCalculator;
import com.tomato.live.order.entity.Order;
import com.tomato.live.order.entity.OrderEvent;
import com.tomato.live.order.enums.OrderStatus;
import com.tomato.live.support.dto.SupportDelayDetails;
import com.tomato.live.support.enums.DelayReason;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

@Component
@RequiredArgsConstructor
public class DelayClassifier {

    private static final long MAX_UNAVAILABILITY_EVIDENCE_GAP_SECONDS =
            35L;

    private final TravelTimeCalculator travelTimeCalculator;

    public SupportDelayDetails classify(
            Order order,
            List<OrderEvent> orderEvents,
            Instant now
    ) {

        Objects.requireNonNull(order, "Order is required");
        Objects.requireNonNull(orderEvents, "Events are required");
        Objects.requireNonNull(now, "Evaluation time is required");

        if (order.getStatus() == OrderStatus.CANCELLED) {

            return buildResult(
                    order,
                    false,
                    DelayReason.NOT_APPLICABLE,
                    null,
                    now,
                    "The order has been cancelled."
            );
        }

        if (order.getCreatedAt() == null
                || order.getPromisedAt() == null
                || order.getPromisedAt()
                .isBefore(order.getCreatedAt())) {

            return buildResult(
                    order,
                    false,
                    DelayReason.UNKNOWN,
                    null,
                    now,
                    "Required delivery timing information is unavailable."
            );
        }

        List<OrderEvent> events = orderEvents.stream()
                .filter(event -> event.getCreatedAt() != null)
                .filter(event ->
                        !event.getCreatedAt()
                                .isBefore(order.getCreatedAt())
                )
                .filter(event ->
                        !event.getCreatedAt().isAfter(now)
                )
                .sorted(
                        Comparator.comparing(
                                OrderEvent::getCreatedAt
                        )
                )
                .toList();

        Instant deliveredAt = findStatusTime(
                events,
                OrderStatus.DELIVERED
        );

        Instant evaluationEnd = now;

        // Delivered orders must be evaluated using their
        // actual delivery time, not the current time.
        if (order.getStatus() == OrderStatus.DELIVERED) {

            if (deliveredAt == null) {

                return buildResult(
                        order,
                        false,
                        DelayReason.UNKNOWN,
                        null,
                        now,
                        "The recorded delivery timestamp is unavailable."
                );
            }

            evaluationEnd = deliveredAt;
        }

        if (!evaluationEnd.isAfter(order.getPromisedAt())) {

            return buildResult(
                    order,
                    false,
                    DelayReason.ON_TIME,
                    0L,
                    now,
                    order.getStatus() == OrderStatus.DELIVERED
                            ? "The order was delivered within "
                            + "the promised delivery time."
                            : "The order has not exceeded "
                            + "the promised delivery time."
            );
        }

        long delaySeconds = secondsBetween(
                order.getPromisedAt(),
                evaluationEnd
        );

        // A positive sub-second delay is still a delay.
        delaySeconds = Math.max(1L, delaySeconds);

        Instant paidAt = order.getPaidAt();

        Instant readyAt = findStatusTime(
                events,
                OrderStatus.READY
        );

        Instant assignedAt = findEventTime(
                events,
                "RIDER_ASSIGNED"
        );

        // Validate the historical stage boundaries before
        // using them to establish a delay reason.
        if (!isValidTimeline(
                order,
                paidAt,
                readyAt,
                assignedAt,
                evaluationEnd
        )) {

            return buildResult(
                    order,
                    true,
                    DelayReason.UNKNOWN,
                    delaySeconds,
                    now,
                    "The order is late, but its recorded "
                            + "timeline is incomplete or inconsistent."
            );
        }

        long preparationAllowance =
                travelTimeCalculator.getPreparationSeconds();

        long assignmentAllowance =
                travelTimeCalculator.getAssignmentSeconds();

        // Derive the travel allowance from the original
        // promised delivery window.
        long promisedDuration = secondsBetween(
                order.getCreatedAt(),
                order.getPromisedAt()
        );

        long travelAllowance = Math.max(
                0L,
                promisedDuration
                        - preparationAllowance
                        - assignmentAllowance
        );

        StageOverrun largestOverrun = new StageOverrun(
                DelayReason.UNKNOWN,
                0L
        );

        // Stage 1: Payment waiting.
        Instant paymentEnd = paidAt == null
                ? evaluationEnd
                : paidAt;

        long paymentDuration = secondsBetween(
                order.getCreatedAt(),
                paymentEnd
        );

        largestOverrun = selectLargest(
                largestOverrun,
                DelayReason.PAYMENT_DELAY,
                paymentDuration
        );

        // Stage 2: Restaurant acceptance and preparation.
        if (paidAt != null) {

            Instant kitchenEnd = readyAt == null
                    ? evaluationEnd
                    : readyAt;

            long kitchenDuration = secondsBetween(
                    paidAt,
                    kitchenEnd
            );

            long kitchenOverrun = calculateOverrun(
                    kitchenDuration,
                    preparationAllowance
            );

            largestOverrun = selectLargest(
                    largestOverrun,
                    DelayReason.KITCHEN_DELAY,
                    kitchenOverrun
            );
        }

        // Stage 3: Rider assignment.
        if (readyAt != null) {

            Instant assignmentEnd = assignedAt == null
                    ? evaluationEnd
                    : assignedAt;

            long assignmentDuration = secondsBetween(
                    readyAt,
                    assignmentEnd
            );

            long assignmentOverrun = calculateOverrun(
                    assignmentDuration,
                    assignmentAllowance
            );

            if (assignmentOverrun > 0) {

                DelayReason assignmentReason =
                        classifyAssignmentDelay(
                                events,
                                readyAt,
                                assignmentEnd,
                                assignmentOverrun
                        );

                largestOverrun = selectLargest(
                        largestOverrun,
                        assignmentReason,
                        assignmentOverrun
                );
            }
        }

        // Stage 4: Rider pickup and delivery.
        if (assignedAt != null) {

            long riderDuration = secondsBetween(
                    assignedAt,
                    evaluationEnd
            );

            long riderOverrun = calculateOverrun(
                    riderDuration,
                    travelAllowance
            );

            largestOverrun = selectLargest(
                    largestOverrun,
                    DelayReason.RIDER_DELAY,
                    riderOverrun
            );
        }

        return buildResult(
                order,
                true,
                largestOverrun.reason(),
                delaySeconds,
                now,
                buildExplanation(largestOverrun.reason())
        );
    }

    private DelayReason classifyAssignmentDelay(
            List<OrderEvent> events,
            Instant start,
            Instant end,
            long assignmentOverrun
    ) {

        if (assignmentOverrun <= 0) {
            return DelayReason.UNKNOWN;
        }

        long unavailableSeconds = 0L;

        long expiredOfferSeconds = 0L;

        Instant lastUnavailableObservation = null;

        Instant offerCreatedAt = null;

        for (OrderEvent event : events) {

            Instant eventTime = event.getCreatedAt();

            if (eventTime.isBefore(start)
                    || eventTime.isAfter(end)) {

                continue;
            }

            switch (event.getEventType()) {

                case "NO_RIDER_AVAILABLE",
                     "RIDER_BECAME_UNAVAILABLE" -> {

                    // Count only intervals bounded by consecutive
                    // observations of rider unavailability.
                    if (lastUnavailableObservation != null) {

                        Duration observationGap = Duration.between(
                                lastUnavailableObservation,
                                eventTime
                        );

                        if (!observationGap.isNegative()
                                && observationGap.compareTo(
                                Duration.ofSeconds(
                                        MAX_UNAVAILABILITY_EVIDENCE_GAP_SECONDS
                                )
                        ) <= 0) {

                            unavailableSeconds +=
                                    observationGap.getSeconds();
                        }
                    }

                    // A large gap is not counted, but the current
                    // observation starts a new evidence interval.
                    lastUnavailableObservation = eventTime;

                    offerCreatedAt = null;
                }

                case "RIDER_OFFER_CREATED" -> {

                    // An offer interrupts unavailability evidence.
                    lastUnavailableObservation = null;

                    offerCreatedAt = eventTime;
                }

                case "RIDER_OFFER_EXPIRED" -> {

                    if (offerCreatedAt != null) {

                        expiredOfferSeconds += secondsBetween(
                                offerCreatedAt,
                                eventTime
                        );
                    }

                    offerCreatedAt = null;

                    lastUnavailableObservation = null;
                }

                case "DISPATCH_ROUND_EXHAUSTED",
                     "RIDER_OFFER_CANCELLED",
                     "RIDER_ASSIGNED" -> {

                    // These events interrupt the current
                    // unavailability observation sequence.
                    lastUnavailableObservation = null;

                    offerCreatedAt = null;
                }

                default -> {
                    // Other events do not establish
                    // rider assignment delay evidence.
                }
            }
        }

        // Do not extend unavailability evidence beyond
        // the last recorded observation.
        //
        // Missing observations may indicate worker downtime,
        // message delivery delays or incomplete event history.

        // A specific reason must explain more than half
        // of the measured assignment overrun.
        long minimumRequiredEvidence =
                assignmentOverrun / 2L;

        if (expiredOfferSeconds > unavailableSeconds
                && expiredOfferSeconds > minimumRequiredEvidence) {

            return DelayReason.OFFERS_TIMED_OUT;
        }

        if (unavailableSeconds > expiredOfferSeconds
                && unavailableSeconds > minimumRequiredEvidence) {

            return DelayReason.NO_RIDER_AVAILABLE;
        }

        // Insufficient or equally strong evidence must not
        // produce an unsupported specific delay reason.
        return DelayReason.UNKNOWN;
    }

    private boolean isValidTimeline(
            Order order,
            Instant paidAt,
            Instant readyAt,
            Instant assignedAt,
            Instant end
    ) {

        Instant createdAt = order.getCreatedAt();

        if (end.isBefore(createdAt)) {
            return false;
        }

        if (paidAt != null
                && !isWithin(paidAt, createdAt, end)) {

            return false;
        }

        if (readyAt != null
                && (paidAt == null
                || !isWithin(readyAt, paidAt, end))) {

            return false;
        }

        if (assignedAt != null
                && (readyAt == null
                || !isWithin(assignedAt, readyAt, end))) {

            return false;
        }

        return switch (order.getStatus()) {

            case PLACED ->
                    readyAt == null
                            && assignedAt == null;

            case ACCEPTED ->
                    paidAt != null
                            && readyAt == null
                            && assignedAt == null;

            case READY ->
                    paidAt != null
                            && readyAt != null
                            && ((order.getRider() == null)
                            == (assignedAt == null));

            case PICKED_UP, DELIVERED ->
                    paidAt != null
                            && readyAt != null
                            && assignedAt != null
                            && order.getRider() != null;

            case CANCELLED -> false;
        };
    }

    private boolean isWithin(
            Instant value,
            Instant start,
            Instant end
    ) {

        return !value.isBefore(start)
                && !value.isAfter(end);
    }

    private Instant findStatusTime(
            List<OrderEvent> events,
            OrderStatus status
    ) {

        return events.stream()
                .filter(event ->
                        "ORDER_STATUS_CHANGED".equals(
                                event.getEventType()
                        )
                )
                .filter(event ->
                        event.getToStatus() == status
                )
                .map(OrderEvent::getCreatedAt)
                .findFirst()
                .orElse(null);
    }

    private Instant findEventTime(
            List<OrderEvent> events,
            String eventType
    ) {

        return events.stream()
                .filter(event ->
                        eventType.equals(event.getEventType())
                )
                .map(OrderEvent::getCreatedAt)
                .findFirst()
                .orElse(null);
    }

    private long secondsBetween(
            Instant start,
            Instant end
    ) {

        return Math.max(
                0L,
                Duration.between(start, end).getSeconds()
        );
    }

    private long calculateOverrun(
            long actualSeconds,
            long allowedSeconds
    ) {

        return Math.max(
                0L,
                actualSeconds - allowedSeconds
        );
    }

    private StageOverrun selectLargest(
            StageOverrun current,
            DelayReason candidateReason,
            long candidateSeconds
    ) {

        if (candidateSeconds > current.seconds()) {

            return new StageOverrun(
                    candidateReason,
                    candidateSeconds
            );
        }

        return current;
    }

    private String buildExplanation(DelayReason reason) {

        return switch (reason) {

            case PAYMENT_DELAY ->
                    "Payment waiting contributed the largest "
                            + "measured delay.";

            case KITCHEN_DELAY ->
                    "Restaurant acceptance or food preparation "
                            + "exceeded its expected duration.";

            case NO_RIDER_AVAILABLE ->
                    "Recorded dispatch attempts indicate "
                            + "difficulty finding an eligible rider.";

            case OFFERS_TIMED_OUT ->
                    "Recorded rider offers expired before "
                            + "being accepted.";

            case RIDER_DELAY ->
                    "The rider pickup and delivery stage "
                            + "exceeded its estimated duration.";

            case UNKNOWN ->
                    "The order is late, but the available "
                            + "evidence does not establish "
                            + "a reliable delay reason.";

            case ON_TIME ->
                    "The order is within its promised "
                            + "delivery time.";

            case NOT_APPLICABLE ->
                    "Delay classification is not applicable "
                            + "to a cancelled order.";
        };
    }

    private SupportDelayDetails buildResult(
            Order order,
            boolean late,
            DelayReason reason,
            Long delaySeconds,
            Instant evaluatedAt,
            String explanation
    ) {

        return new SupportDelayDetails(
                order.getId(),
                order.getStatus().name(),
                late,
                reason,
                delaySeconds,
                order.getPromisedAt(),
                evaluatedAt,
                explanation
        );
    }

    private record StageOverrun(
            DelayReason reason,
            long seconds
    ) {
    }
}