package com.tomato.live.dispatch.scheduler;

import com.tomato.live.dispatch.service.OutboxPublisher;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class OutboxScheduler {

    private static final int MAX_EVENTS_PER_RUN = 50;

    private final OutboxPublisher outboxPublisher;

    @Scheduled(
            fixedDelayString =
                    "${tomato.dispatch.outbox-poll-interval-ms:500}",
            scheduler = "outboxTaskScheduler"
    )
    public void publishPendingEvents() {

        for (int i = 0; i < MAX_EVENTS_PER_RUN; i++) {

            if (Thread.currentThread().isInterrupted()) {
                return;
            }

            try {

                boolean processed =
                        outboxPublisher.publishNextEvent();

                if (!processed) {
                    return;
                }

            } catch (Exception exception) {

                log.error(
                        "Outbox scheduler execution failed",
                        exception
                );

                return;
            }
        }
    }
}