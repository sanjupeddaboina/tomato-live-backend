package com.tomato.live.dispatch.service;

import com.tomato.live.dispatch.entity.OutboxEvent;
import com.tomato.live.dispatch.repository.OutboxEventRepository;
import com.tomato.live.order.repository.OrderRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class OutboxPublisher {

    private static final int MAX_RETRY_DELAY_SECONDS = 60;

    private static final int MAX_ERROR_LENGTH = 1000;

    private final OutboxEventRepository outboxEventRepository;

    private final RabbitMessagePublisher rabbitMessagePublisher;

    private final OrderRepository orderRepository;

    @Transactional
    public boolean publishNextEvent() {

        List<OutboxEvent> events =
                outboxEventRepository
                        .findUnpublishedEventsForUpdate(1);

        if (events.isEmpty()) {
            return false;
        }

        OutboxEvent event = events.get(0);

        try {

            rabbitMessagePublisher.publish(event);

        } catch (InterruptedException exception) {

            Thread.currentThread().interrupt();

            throw new IllegalStateException(
                    "Outbox publisher interrupted",
                    exception
            );

        } catch (Exception exception) {

            recordFailure(event, exception);

            return true;
        }

        event.setPublishedAt(
                orderRepository.getDatabaseTime()
        );

        event.setLastError(null);

        outboxEventRepository.save(event);

        log.debug(
                "Published outbox event: {}, type: {}",
                event.getId(),
                event.getEventType()
        );

        return true;
    }

    private void recordFailure(
            OutboxEvent event,
            Exception exception
    ) {

        int attempts = event.getAttempts() == Integer.MAX_VALUE
                ? Integer.MAX_VALUE
                : event.getAttempts() + 1;

        event.setAttempts(attempts);

        long retryDelaySeconds = Math.min(
                MAX_RETRY_DELAY_SECONDS,
                1L << Math.min(attempts, 6)
        );

        Instant now = orderRepository.getDatabaseTime();

        event.setAvailableAt(
                now.plusSeconds(retryDelaySeconds)
        );

        String error = exception.getClass().getSimpleName()
                + ": "
                + exception.getMessage();

        if (error.length() > MAX_ERROR_LENGTH) {

            error = error.substring(
                    0,
                    MAX_ERROR_LENGTH
            );
        }

        event.setLastError(error);

        outboxEventRepository.save(event);

        log.warn(
                "Outbox publication failed. Event: {}, "
                        + "attempts: {}, retry in {} seconds",
                event.getId(),
                attempts,
                retryDelaySeconds
        );
    }
}