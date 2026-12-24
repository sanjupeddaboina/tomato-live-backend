package com.tomato.live.support.service;

import com.tomato.live.common.service.TravelTimeCalculator;
import com.tomato.live.order.entity.Order;
import com.tomato.live.order.entity.OrderEvent;
import com.tomato.live.order.enums.OrderStatus;
import com.tomato.live.support.dto.SupportDelayDetails;
import com.tomato.live.support.enums.DelayReason;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DelayClassifierTest {

    private static final Instant CREATED_AT =
            Instant.parse("2026-12-24T10:00:00Z");

    private static final Instant PROMISED_AT =
            CREATED_AT.plusSeconds(1800);

    private DelayClassifier classifier;

    @BeforeEach
    void setUp() {

        TravelTimeCalculator calculator =
                new TravelTimeCalculator(
                        1.3,
                        20.0,
                        15,
                        5
                );

        classifier = new DelayClassifier(calculator);
    }

    // T2.1
    @Test
    void activeOrderWithinPromisedTimeIsOnTime() {

        Order order = createOrder(
                OrderStatus.PLACED,
                null,
                false
        );

        SupportDelayDetails result = classifier.classify(
                order,
                List.of(),
                at(10)
        );

        assertFalse(result.late());
        assertEquals(DelayReason.ON_TIME, result.delayReason());
        assertEquals(0L, result.delaySeconds());
    }

    // T2.2
    @Test
    void deliveredWithinPromisedTimeIsOnTime() {

        Order order = createOrder(
                OrderStatus.DELIVERED,
                at(1),
                true
        );

        SupportDelayDetails result = classifier.classify(
                order,
                List.of(
                        readyEvent(12),
                        assignedEvent(15),
                        pickedUpEvent(17),
                        deliveredEvent(25)
                ),
                at(60)
        );

        assertFalse(result.late());
        assertEquals(DelayReason.ON_TIME, result.delayReason());
        assertEquals(0L, result.delaySeconds());
    }

    // T2.3
    @Test
    void cancelledOrderIsNotApplicable() {

        Order order = createOrder(
                OrderStatus.CANCELLED,
                at(1),
                false
        );

        SupportDelayDetails result = classifier.classify(
                order,
                List.of(),
                at(60)
        );

        assertFalse(result.late());

        assertEquals(
                DelayReason.NOT_APPLICABLE,
                result.delayReason()
        );

        assertNull(result.delaySeconds());
    }

    // T2.4
    @Test
    void excessivePaymentWaitingProducesPaymentDelay() {

        Order order = createOrder(
                OrderStatus.PLACED,
                null,
                false
        );

        SupportDelayDetails result = classifier.classify(
                order,
                List.of(),
                at(40)
        );

        assertLate(
                result,
                DelayReason.PAYMENT_DELAY,
                600L
        );
    }

    // T2.5
    @Test
    void excessivePreparationProducesKitchenDelay() {

        Order order = createOrder(
                OrderStatus.ACCEPTED,
                at(1),
                false
        );

        SupportDelayDetails result = classifier.classify(
                order,
                List.of(),
                at(40)
        );

        assertLate(
                result,
                DelayReason.KITCHEN_DELAY,
                600L
        );
    }

    // T2.6 — Repeated observations support rider unavailability.
    @Test
    void unavailableRidersProduceNoRiderAvailable() {
        assertUnavailabilityEvidence(30, 30, DelayReason.NO_RIDER_AVAILABLE);
    }

    // T2.7
    // Two expired offers cannot explain a long
    // assignment overrun.

    @Test
    void insufficientExpiredOfferEvidenceProducesUnknown() {

        Order order = createOrder(
                OrderStatus.READY,
                at(1),
                false
        );

        SupportDelayDetails result = classifier.classify(
                order,
                List.of(
                        readyEvent(15),

                        dispatchEvent(
                                "RIDER_OFFER_CREATED",
                                at(15)
                        ),

                        dispatchEvent(
                                "RIDER_OFFER_EXPIRED",
                                at(15).plusSeconds(30)
                        ),

                        dispatchEvent(
                                "RIDER_OFFER_CREATED",
                                at(16)
                        ),

                        dispatchEvent(
                                "RIDER_OFFER_EXPIRED",
                                at(16).plusSeconds(30)
                        )
                ),
                at(40)
        );

        assertLate(
                result,
                DelayReason.UNKNOWN,
                600L
        );
    }

    // T2.8
    @Test
    void excessiveRiderTravelProducesRiderDelay() {

        Order order = createOrder(
                OrderStatus.PICKED_UP,
                at(1),
                true
        );

        SupportDelayDetails result = classifier.classify(
                order,
                List.of(
                        readyEvent(15),
                        assignedEvent(18),
                        pickedUpEvent(20)
                ),
                at(45)
        );

        assertLate(
                result,
                DelayReason.RIDER_DELAY,
                900L
        );
    }

    // T2.9
    @Test
    void missingAssignmentEvidenceProducesUnknown() {

        Order order = createOrder(
                OrderStatus.READY,
                at(1),
                false
        );

        SupportDelayDetails result = classifier.classify(
                order,
                List.of(
                        readyEvent(15)
                ),
                at(40)
        );

        assertLate(
                result,
                DelayReason.UNKNOWN,
                600L
        );
    }

    // T2.10
    @Test
    void largestStageOverrunDeterminesDelayReason() {

        Order order = createOrder(
                OrderStatus.DELIVERED,
                at(1),
                true
        );

        SupportDelayDetails result = classifier.classify(
                order,
                List.of(
                        readyEvent(26),

                        dispatchEvent(
                                "NO_RIDER_AVAILABLE",
                                at(26)
                        ),

                        assignedEvent(33),
                        pickedUpEvent(35),
                        deliveredEvent(45)
                ),
                at(60)
        );

        assertLate(
                result,
                DelayReason.KITCHEN_DELAY,
                900L
        );
    }

    // T2.11
    @Test
    void deliveredOrderDelayDoesNotIncreaseOverTime() {

        Order order = createOrder(
                OrderStatus.DELIVERED,
                at(1),
                true
        );

        List<OrderEvent> events = List.of(
                readyEvent(15),
                assignedEvent(18),
                pickedUpEvent(20),
                deliveredEvent(45)
        );

        SupportDelayDetails first = classifier.classify(
                order,
                events,
                at(60)
        );

        SupportDelayDetails second = classifier.classify(
                order,
                events,
                at(300)
        );

        assertLate(
                first,
                DelayReason.RIDER_DELAY,
                900L
        );

        assertLate(
                second,
                DelayReason.RIDER_DELAY,
                900L
        );

        assertEquals(
                first.delaySeconds(),
                second.delaySeconds()
        );

        assertEquals(
                first.delayReason(),
                second.delayReason()
        );
    }

    // T2.12
    @Test
    void inconsistentTimelineProducesUnknown() {

        Order order = createOrder(
                OrderStatus.READY,
                at(20),
                false
        );

        // Food cannot become READY before payment.
        SupportDelayDetails result = classifier.classify(
                order,
                List.of(
                        readyEvent(10)
                ),
                at(40)
        );

        assertLate(
                result,
                DelayReason.UNKNOWN,
                600L
        );
    }

    // T2.13
    @Test
    void exactlyAtPromisedTimeIsOnTime() {

        Order order = createOrder(
                OrderStatus.PLACED,
                null,
                false
        );

        SupportDelayDetails result = classifier.classify(
                order,
                List.of(),
                PROMISED_AT
        );

        assertFalse(result.late());
        assertEquals(DelayReason.ON_TIME, result.delayReason());
        assertEquals(0L, result.delaySeconds());
    }

    // T2.14
    @Test
    void positiveSubSecondDelayIsStillLate() {

        Order order = createOrder(
                OrderStatus.PLACED,
                null,
                false
        );

        SupportDelayDetails result = classifier.classify(
                order,
                List.of(),
                PROMISED_AT.plusMillis(500)
        );

        assertLate(
                result,
                DelayReason.PAYMENT_DELAY,
                1L
        );
    }

    // T2.15
    // Assignment duration: 1500 seconds.
    // Assignment allowance: 300 seconds.
    // Assignment overrun: 1200 seconds.
    // Expired offer evidence: 630 seconds.
    // Evidence exceeds 50% of the assignment overrun.

    @Test
    void sufficientExpiredOfferEvidenceProducesOffersTimedOut() {

        Order order = createOrder(
                OrderStatus.READY,
                at(1),
                false
        );

        List<OrderEvent> events = new ArrayList<>();

        events.add(readyEvent(15));

        // 21 expired offers, each lasting 30 seconds.
        // Include a 5-second gap between consecutive offers.
        for (int i = 0; i < 21; i++) {

            Instant offerCreatedAt =
                    at(15).plusSeconds(i * 35L);

            events.add(
                    dispatchEvent(
                            "RIDER_OFFER_CREATED",
                            offerCreatedAt
                    )
            );

            events.add(
                    dispatchEvent(
                            "RIDER_OFFER_EXPIRED",
                            offerCreatedAt.plusSeconds(30)
                    )
            );
        }

        SupportDelayDetails result = classifier.classify(
                order,
                events,
                at(40)
        );

        assertLate(
                result,
                DelayReason.OFFERS_TIMED_OUT,
                600L
        );
    }

    // T2.16
    // Assignment overrun: 1200 seconds.
    // Expired offer evidence: 600 seconds.
    // Exactly 50% is not sufficient for a specific reason.

    @Test
    void evidenceAtExactThresholdProducesUnknown() {

        Order order = createOrder(
                OrderStatus.READY,
                at(1),
                false
        );

        List<OrderEvent> events = new ArrayList<>();

        events.add(readyEvent(15));

        // 20 expired offers, each lasting 30 seconds.
        for (int i = 0; i < 20; i++) {

            Instant offerCreatedAt =
                    at(15).plusSeconds(i * 35L);

            events.add(
                    dispatchEvent(
                            "RIDER_OFFER_CREATED",
                            offerCreatedAt
                    )
            );

            events.add(
                    dispatchEvent(
                            "RIDER_OFFER_EXPIRED",
                            offerCreatedAt.plusSeconds(30)
                    )
            );
        }

        SupportDelayDetails result = classifier.classify(
                order,
                events,
                at(40)
        );

        assertLate(
                result,
                DelayReason.UNKNOWN,
                600L
        );
    }

    // T2.17 — One observation cannot establish a duration.
    @Test
    void singleUnavailabilityObservationProducesUnknown() {
        Order order = createOrder(OrderStatus.READY, at(1), false);
        assertLate(classifier.classify(order, List.of(
                readyEvent(15),
                dispatchEvent("NO_RIDER_AVAILABLE", at(15))
        ), at(40)), DelayReason.UNKNOWN, 600L);
    }

    // T2.18 — Two short observation sequences separated by downtime.
    @Test
    void workerDowntimeIsNotCountedAsUnavailability() {
        Order order = createOrder(OrderStatus.READY, at(1), false);
        assertLate(classifier.classify(order, List.of(
                readyEvent(15),
                dispatchEvent("NO_RIDER_AVAILABLE", at(15)),
                dispatchEvent("NO_RIDER_AVAILABLE", at(15).plusSeconds(30)),
                dispatchEvent("NO_RIDER_AVAILABLE", at(35)),
                dispatchEvent("NO_RIDER_AVAILABLE", at(35).plusSeconds(30))
        ), at(40)), DelayReason.UNKNOWN, 600L);
    }

    // T2.19 — Exactly 35 seconds is an accepted gap.
    @Test
    void evidenceAtMaximumGapProducesNoRiderAvailable() {
        assertUnavailabilityEvidence(35, 20, DelayReason.NO_RIDER_AVAILABLE);
    }

    // T2.20 — 36-second gaps must not be counted.
    @Test
    void evidenceBeyondMaximumGapProducesUnknown() {
        assertUnavailabilityEvidence(36, 20, DelayReason.UNKNOWN);
    }

    // T2.21 — An intervening offer breaks the observation sequence.
    @Test
    void offerCreationInterruptsUnavailabilityEvidence() {
        Order order = createOrder(OrderStatus.READY, at(1), false);
        List<OrderEvent> events = new ArrayList<>();
        events.add(readyEvent(15));
        for (int i = 0; i <= 30; i++) {
            Instant observation = at(15).plusSeconds(i * 30L);
            events.add(dispatchEvent("NO_RIDER_AVAILABLE", observation));
            if (i < 30) {
                events.add(dispatchEvent("RIDER_OFFER_CREATED", observation.plusSeconds(1)));
                events.add(dispatchEvent("RIDER_OFFER_CANCELLED", observation.plusSeconds(2)));
            }
        }
        assertLate(classifier.classify(order, events, at(40)),
                DelayReason.UNKNOWN, 600L);
    }

    private void assertUnavailabilityEvidence(
            long gapSeconds, int intervals, DelayReason expectedReason) {
        Order order = createOrder(OrderStatus.READY, at(1), false);
        List<OrderEvent> events = new ArrayList<>();
        events.add(readyEvent(15));
        for (int i = 0; i <= intervals; i++) {
            events.add(dispatchEvent("NO_RIDER_AVAILABLE",
                    at(15).plusSeconds(i * gapSeconds)));
        }
        assertLate(classifier.classify(order, events, at(40)),
                expectedReason, 600L);
    }

    // --------------------------------------------------
    // Test helpers
    // --------------------------------------------------

    private Order createOrder(
            OrderStatus status,
            Instant paidAt,
            boolean riderAssigned
    ) {

        Order order = mock(
                Order.class,
                RETURNS_DEEP_STUBS
        );

        when(order.getId())
                .thenReturn(UUID.randomUUID());

        when(order.getStatus())
                .thenReturn(status);

        when(order.getCreatedAt())
                .thenReturn(CREATED_AT);

        when(order.getPromisedAt())
                .thenReturn(PROMISED_AT);

        when(order.getPaidAt())
                .thenReturn(paidAt);

        if (!riderAssigned) {

            when(order.getRider())
                    .thenReturn(null);
        }

        return order;
    }

    private Instant at(long minutes) {

        return CREATED_AT.plusSeconds(minutes * 60L);
    }

    private OrderEvent readyEvent(long minutes) {

        return statusEvent(
                OrderStatus.ACCEPTED,
                OrderStatus.READY,
                at(minutes)
        );
    }

    private OrderEvent assignedEvent(long minutes) {

        return dispatchEvent(
                "RIDER_ASSIGNED",
                at(minutes)
        );
    }

    private OrderEvent pickedUpEvent(long minutes) {

        return statusEvent(
                OrderStatus.READY,
                OrderStatus.PICKED_UP,
                at(minutes)
        );
    }

    private OrderEvent deliveredEvent(long minutes) {

        return statusEvent(
                OrderStatus.PICKED_UP,
                OrderStatus.DELIVERED,
                at(minutes)
        );
    }

    private OrderEvent statusEvent(
            OrderStatus from,
            OrderStatus to,
            Instant timestamp
    ) {

        OrderEvent event = mock(OrderEvent.class);

        when(event.getEventType())
                .thenReturn("ORDER_STATUS_CHANGED");

        when(event.getFromStatus())
                .thenReturn(from);

        when(event.getToStatus())
                .thenReturn(to);

        when(event.getCreatedAt())
                .thenReturn(timestamp);

        return event;
    }

    private OrderEvent dispatchEvent(
            String eventType,
            Instant timestamp
    ) {

        OrderEvent event = mock(OrderEvent.class);

        when(event.getEventType())
                .thenReturn(eventType);

        when(event.getFromStatus())
                .thenReturn(OrderStatus.READY);

        when(event.getToStatus())
                .thenReturn(OrderStatus.READY);

        when(event.getCreatedAt())
                .thenReturn(timestamp);

        return event;
    }

    private void assertLate(
            SupportDelayDetails result,
            DelayReason expectedReason,
            long expectedDelaySeconds
    ) {

        assertTrue(result.late());

        assertEquals(
                expectedReason,
                result.delayReason()
        );

        assertEquals(
                expectedDelaySeconds,
                result.delaySeconds()
        );

        assertNotNull(result.explanation());

        assertFalse(result.explanation().isBlank());
    }
}
