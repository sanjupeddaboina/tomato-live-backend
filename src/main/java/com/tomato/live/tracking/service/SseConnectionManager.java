package com.tomato.live.tracking.service;

import com.tomato.live.tracking.dto.TrackingEvent;

import lombok.extern.slf4j.Slf4j;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

@Slf4j
@Component
public class SseConnectionManager {

    private static final int LOCK_COUNT = 256;

    private final long connectionTimeoutMs;

    private final Object[] orderLocks =
            new Object[LOCK_COUNT];

    private final AtomicInteger pendingSubscriptions =
            new AtomicInteger();

    private final ConcurrentHashMap<UUID, Set<SseEmitter>>
            connections = new ConcurrentHashMap<>();

    public SseConnectionManager(
            @Value("${tomato.tracking.connection-timeout-ms:1800000}")
            long connectionTimeoutMs
    ) {

        if (connectionTimeoutMs < 60000L
                || connectionTimeoutMs > 86400000L) {

            throw new IllegalArgumentException(
                    "Tracking connection timeout must be "
                            + "between 60000 and 86400000 milliseconds"
            );
        }

        this.connectionTimeoutMs = connectionTimeoutMs;

        for (int i = 0; i < LOCK_COUNT; i++) {

            orderLocks[i] = new Object();
        }
    }

    private Object getOrderLock(UUID orderId) {

        int index = Math.floorMod(
                orderId.hashCode(),
                LOCK_COUNT
        );

        return orderLocks[index];
    }

    public <T> T withOrderLock(
            UUID orderId,
            Supplier<T> operation
    ) {

        synchronized (getOrderLock(orderId)) {

            return operation.get();
        }
    }

    public void runWithOrderLock(
            UUID orderId,
            Runnable operation
    ) {

        synchronized (getOrderLock(orderId)) {

            operation.run();
        }
    }

    public void beginSubscription() {

        pendingSubscriptions.incrementAndGet();
    }

    public void endSubscription() {

        pendingSubscriptions.decrementAndGet();
    }

    public boolean hasTrackingInterest() {

        return pendingSubscriptions.get() > 0
                || !connections.isEmpty();
    }

    public SseEmitter subscribe(
            UUID orderId,
            TrackingEvent initialEvent
    ) {

        return withOrderLock(orderId, () -> {

            SseEmitter emitter =
                    new SseEmitter(connectionTimeoutMs);

            emitter.onCompletion(
                    () -> removeConnection(orderId, emitter)
            );

            emitter.onTimeout(() -> {

                removeConnection(orderId, emitter);

                emitter.complete();
            });

            emitter.onError(
                    error -> removeConnection(orderId, emitter)
            );

            synchronized (emitter) {

                connections.compute(
                        orderId,
                        (id, emitters) -> {

                            if (emitters == null) {

                                emitters =
                                        ConcurrentHashMap.newKeySet();
                            }

                            emitters.add(emitter);

                            return emitters;
                        }
                );

                // The initial snapshot must be sent first.
                sendEvent(
                        orderId,
                        emitter,
                        initialEvent
                );
            }

            log.debug(
                    "Tracking subscriber connected for order {}",
                    orderId
            );

            return emitter;
        });
    }

    public void publish(TrackingEvent event) {

        UUID orderId = event.orderId();

        runWithOrderLock(orderId, () -> {

            Set<SseEmitter> emitters =
                    connections.get(orderId);

            if (emitters == null || emitters.isEmpty()) {

                return;
            }

            for (SseEmitter emitter : emitters) {

                sendEvent(orderId, emitter, event);
            }
        });
    }

    private void sendEvent(
            UUID orderId,
            SseEmitter emitter,
            TrackingEvent event
    ) {

        try {

            synchronized (emitter) {

                Set<SseEmitter> activeEmitters =
                        connections.get(orderId);

                // Do not send events to removed connections.
                if (activeEmitters == null
                        || !activeEmitters.contains(emitter)) {

                    return;
                }

                emitter.send(
                        SseEmitter.event()
                                .name(event.eventType())
                                .data(event)
                );
            }

        } catch (IOException | IllegalStateException ex) {

            removeConnection(orderId, emitter);

            emitter.completeWithError(ex);

            log.debug(
                    "Tracking connection closed for order {}",
                    orderId
            );
        }
    }

    private void removeConnection(
            UUID orderId,
            SseEmitter emitter
    ) {

        connections.computeIfPresent(
                orderId,
                (id, emitters) -> {

                    emitters.remove(emitter);

                    return emitters.isEmpty()
                            ? null
                            : emitters;
                }
        );
    }

    public boolean hasSubscribers(UUID orderId) {

        Set<SseEmitter> emitters =
                connections.get(orderId);

        return emitters != null
                && !emitters.isEmpty();
    }

    public int getSubscriberCount(UUID orderId) {

        Set<SseEmitter> emitters =
                connections.get(orderId);

        return emitters == null
                ? 0
                : emitters.size();
    }

    public void closeConnection(
            UUID orderId,
            SseEmitter emitter
    ) {

        runWithOrderLock(orderId, () -> {

            removeConnection(orderId, emitter);

            synchronized (emitter) {

                emitter.complete();
            }
        });
    }

    public void closeConnections(UUID orderId) {

        runWithOrderLock(orderId, () -> {

            Set<SseEmitter> emitters =
                    connections.remove(orderId);

            if (emitters == null) {

                return;
            }

            for (SseEmitter emitter : emitters) {

                synchronized (emitter) {

                    emitter.complete();
                }
            }
        });
    }

    @Scheduled(
            fixedDelayString =
                    "${tomato.tracking.heartbeat-interval-ms:15000}",
            scheduler = "trackingHeartbeatScheduler"
    )
    public void sendHeartbeat() {

        for (UUID orderId : getSubscribedOrderIds()) {

            try {

                runWithOrderLock(orderId, () -> {

                    Set<SseEmitter> emitters =
                            connections.get(orderId);

                    if (emitters == null || emitters.isEmpty()) {

                        return;
                    }

                    TrackingEvent heartbeat =
                            new TrackingEvent(
                                    orderId,
                                    "heartbeat",
                                    Instant.now(),
                                    null
                            );

                    for (SseEmitter emitter : emitters) {

                        sendEvent(
                                orderId,
                                emitter,
                                heartbeat
                        );
                    }
                });

            } catch (RuntimeException ex) {

                log.warn(
                        "Tracking heartbeat failed for order {}",
                        orderId,
                        ex
                );
            }
        }
    }

    public Set<UUID> getSubscribedOrderIds() {

        return Set.copyOf(connections.keySet());
    }
}