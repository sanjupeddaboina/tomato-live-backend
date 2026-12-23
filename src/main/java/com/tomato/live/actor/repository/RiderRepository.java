package com.tomato.live.actor.repository;

import com.tomato.live.actor.entity.Rider;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface RiderRepository
        extends JpaRepository<Rider, UUID> {

    Optional<Rider> findByUser_Id(UUID userId);

    boolean existsByUser_Id(UUID userId);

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
}