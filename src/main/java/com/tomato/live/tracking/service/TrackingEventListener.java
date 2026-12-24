package com.tomato.live.tracking.service;

import com.tomato.live.common.event.OrderTrackingChangedEvent;
import com.tomato.live.common.event.RiderLocationChangedEvent;
import com.tomato.live.tracking.dto.TrackingEvent;
import com.tomato.live.tracking.dto.TrackingSnapshot;

import lombok.extern.slf4j.Slf4j;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Slf4j
@Component
public class TrackingEventListener {

    private final SseConnectionManager connectionManager;

    private final TrackingSnapshotService snapshotService;

    private final ThreadPoolTaskExecutor executor;

    public TrackingEventListener(
            SseConnectionManager connectionManager,
            TrackingSnapshotService snapshotService,
            @Qualifier("trackingTaskExecutor")
            ThreadPoolTaskExecutor executor
    ) {

        this.connectionManager = connectionManager;
        this.snapshotService = snapshotService;
        this.executor = executor;
    }

    /**
     * Processes order changes only after the database
     * transaction has committed successfully.
     */
    @TransactionalEventListener(
            phase = TransactionPhase.AFTER_COMMIT
    )
    public void handleOrderChanged(
            OrderTrackingChangedEvent event
    ) {

        // Do not discard events based only on the current
        // subscriber count. A subscription may be initializing.
        submit(() -> publishOrderUpdate(event.orderId()));
    }

    /**
     * Processes successful rider location updates
     * asynchronously.
     */
    @EventListener
    public void handleLocationChanged(
            RiderLocationChangedEvent event
    ) {

        // Include subscriptions currently being initialized.
        if (!connectionManager.hasTrackingInterest()) {

            return;
        }

        submit(() -> publishLocationUpdates(
                event.riderId()
        ));
    }

    /**
     * Coordinates snapshot retrieval and event publication
     * with initial subscription registration.
     */
    private void publishOrderUpdate(UUID orderId) {

        connectionManager.runWithOrderLock(
                orderId,
                () -> {

                    // Check subscribers only after acquiring
                    // the same lock used during subscription.
                    if (!connectionManager.hasSubscribers(
                            orderId
                    )) {

                        return;
                    }

                    TrackingSnapshot snapshot =
                            snapshotService.getSnapshot(orderId);

                    connectionManager.publish(
                            new TrackingEvent(
                                    orderId,
                                    "status",
                                    Instant.now(),
                                    snapshot
                            )
                    );

                    if (isTerminal(snapshot)) {

                        connectionManager.closeConnections(
                                orderId
                        );
                    }
                }
        );
    }

    /**
     * Retrieves only active orders assigned to the
     * moving rider.
     */
    private void publishLocationUpdates(UUID riderId) {

        if (!connectionManager.hasTrackingInterest()) {

            return;
        }

        List<UUID> activeOrderIds =
                snapshotService.getActiveOrderIdsForRider(
                        riderId
                );

        for (UUID orderId : activeOrderIds) {

            try {

                publishLocationUpdate(
                        orderId,
                        riderId
                );

            } catch (Exception ex) {

                log.warn(
                        "Tracking location update failed for order {}",
                        orderId,
                        ex
                );
            }
        }
    }

    /**
     * Synchronizes location snapshot retrieval and
     * publication with subscription initialization.
     */
    private void publishLocationUpdate(
            UUID orderId,
            UUID riderId
    ) {

        connectionManager.runWithOrderLock(
                orderId,
                () -> {

                    // A subscription may have completed
                    // while this worker waited for the lock.
                    if (!connectionManager.hasSubscribers(
                            orderId
                    )) {

                        return;
                    }

                    TrackingSnapshot snapshot =
                            snapshotService.getSnapshot(orderId);

                    // Preserve assignment and terminal
                    // status validation.
                    if (!riderId.equals(snapshot.riderId())
                            || isTerminal(snapshot)) {

                        return;
                    }

                    connectionManager.publish(
                            new TrackingEvent(
                                    orderId,
                                    "location",
                                    Instant.now(),
                                    snapshot
                            )
                    );
                }
        );
    }

    private boolean isTerminal(
            TrackingSnapshot snapshot
    ) {

        return "DELIVERED".equals(snapshot.status())
                || "CANCELLED".equals(snapshot.status());
    }

    /**
     * Executes tracking tasks asynchronously.
     */
    private void submit(Runnable task) {

        try {

            executor.execute(() -> {

                try {

                    task.run();

                } catch (Exception ex) {

                    log.warn(
                            "Tracking event processing failed",
                            ex
                    );
                }
            });

        } catch (RuntimeException ex) {

            log.warn(
                    "Tracking executor could not accept event",
                    ex
            );
        }
    }
}