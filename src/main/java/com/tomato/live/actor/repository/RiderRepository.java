
package com.tomato.live.actor.repository;

import com.tomato.live.actor.entity.Rider;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface RiderRepository
        extends JpaRepository<Rider, UUID> {

    Optional<Rider> findByUser_Id(UUID userId);

    boolean existsByUser_Id(UUID userId);

    // Used by dispatch workers to select riders
    // with available capacity without waiting.
    @Query(value = """
            SELECT active_load
            FROM riders
            WHERE id = :riderId
              AND active_load < capacity
              AND active_load < 2
            FOR UPDATE SKIP LOCKED
            """, nativeQuery = true)
    Optional<Integer> lockAvailableRider(
            @Param("riderId") UUID riderId
    );

    // Used by lifecycle operations regardless
    // of the rider's current capacity.
    @Query(value = """
            SELECT active_load
            FROM riders
            WHERE id = :riderId
            FOR UPDATE
            """, nativeQuery = true)
    Optional<Integer> lockRider(
            @Param("riderId") UUID riderId
    );

    @Modifying(flushAutomatically = true)
    @Query(value = """
            UPDATE riders
            SET active_load = active_load + 1,
                updated_at = clock_timestamp()
            WHERE id = :riderId
              AND active_load < capacity
            """, nativeQuery = true)
    int reserveSlot(
            @Param("riderId") UUID riderId
    );

    @Modifying(flushAutomatically = true)
    @Query(value = """
            UPDATE riders
            SET active_load = active_load - 1,
                updated_at = clock_timestamp()
            WHERE id = :riderId
              AND active_load > 0
            """, nativeQuery = true)
    int releaseSlot(
            @Param("riderId") UUID riderId
    );

    // Retrieve lightweight capacity information
// for nearby online riders.
    @Query(value = """
        SELECT
            id AS "riderId",
            capacity AS "capacity",
            active_load AS "activeLoad"
        FROM riders
        WHERE id IN (:riderIds)
          AND active_load < capacity
          AND active_load < 2
        """, nativeQuery = true)
    List<RiderCapacityView> findAvailableCapacity(
            @Param("riderIds") Collection<UUID> riderIds
    );

    // Read-only projection used for surge decisions.
    interface RiderCapacityView {

        UUID getRiderId();

        int getCapacity();

        int getActiveLoad();
    }
}
