package com.tomato.live.dispatch.repository;

import com.tomato.live.dispatch.entity.OutboxEvent;
import com.tomato.live.dispatch.enums.DispatchEventType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface OutboxEventRepository
        extends JpaRepository<OutboxEvent, UUID> {

    @Query(value = """
            SELECT *
            FROM outbox_events
            WHERE published_at IS NULL
              AND available_at <= clock_timestamp()
            ORDER BY available_at ASC,
                     created_at ASC,
                     id ASC
            LIMIT :batchSize
            FOR UPDATE SKIP LOCKED
            """, nativeQuery = true)
    List<OutboxEvent> findUnpublishedEventsForUpdate(
            @Param("batchSize") int batchSize
    );

    boolean existsByAggregateIdAndEventTypeAndPublishedAtIsNull(
            UUID aggregateId,
            DispatchEventType eventType
    );

    long countByPublishedAtIsNull();
}