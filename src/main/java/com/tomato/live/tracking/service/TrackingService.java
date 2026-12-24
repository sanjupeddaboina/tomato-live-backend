package com.tomato.live.tracking.service;

import com.tomato.live.auth.security.AuthenticatedActorProvider;
import com.tomato.live.common.exception.ResourceNotFoundException;
import com.tomato.live.order.entity.Order;
import com.tomato.live.order.repository.OrderRepository;
import com.tomato.live.order.service.OrderAuthorizationService;
import com.tomato.live.tracking.dto.TrackingEvent;
import com.tomato.live.tracking.dto.TrackingSnapshot;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.time.Instant;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class TrackingService {

    private final OrderRepository orderRepository;

    private final AuthenticatedActorProvider actorProvider;

    private final OrderAuthorizationService authorizationService;

    private final TrackingSnapshotService snapshotService;

    private final SseConnectionManager connectionManager;

    private final PlatformTransactionManager transactionManager;

    public SseEmitter subscribe(UUID orderId) {

        var actor = actorProvider.getCurrentActor();

        // Mark the subscription as being initialized.
        connectionManager.beginSubscription();

        try {

            return connectionManager.withOrderLock(
                    orderId,
                    () -> {

                        // Start the database transaction only
                        // after acquiring the order lock.
                        TransactionTemplate transaction =
                                new TransactionTemplate(
                                        transactionManager
                                );

                        transaction.setReadOnly(true);

                        TrackingSnapshot snapshot =
                                transaction.execute(status -> {

                                    Order order =
                                            orderRepository.findById(orderId)
                                                    .orElseThrow(() ->
                                                            new ResourceNotFoundException(
                                                                    "ORDER_NOT_FOUND",
                                                                    "Order not found"
                                                            )
                                                    );

                                    // Preserve existing order
                                    // ownership validation.
                                    authorizationService.requireOrderAccess(
                                            order,
                                            actor
                                    );

                                    return snapshotService.buildSnapshot(
                                            order
                                    );
                                });

                        if (snapshot == null) {

                            throw new IllegalStateException(
                                    "Tracking snapshot could not be created"
                            );
                        }

                        // The database transaction has completed.
                        TrackingEvent initialEvent =
                                new TrackingEvent(
                                        orderId,
                                        "snapshot",
                                        Instant.now(),
                                        snapshot
                                );

                        SseEmitter emitter =
                                connectionManager.subscribe(
                                        orderId,
                                        initialEvent
                                );

                        // Terminal orders receive their final
                        // snapshot and immediately disconnect.
                        if (isTerminal(snapshot)) {

                            connectionManager.closeConnection(
                                    orderId,
                                    emitter
                            );
                        }

                        return emitter;
                    }
            );

        } finally {

            // Always clear the initialization marker,
            // including authorization or database failures.
            connectionManager.endSubscription();
        }
    }

    private boolean isTerminal(
            TrackingSnapshot snapshot
    ) {

        return "DELIVERED".equals(snapshot.status())
                || "CANCELLED".equals(snapshot.status());
    }
}