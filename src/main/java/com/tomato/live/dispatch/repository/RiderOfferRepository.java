package com.tomato.live.dispatch.repository;

import com.tomato.live.dispatch.entity.RiderOffer;
import com.tomato.live.dispatch.enums.OfferStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface RiderOfferRepository
        extends JpaRepository<RiderOffer, UUID> {

    boolean existsByOrder_IdAndStatus(
            UUID orderId,
            OfferStatus status
    );

    Optional<RiderOffer> findByOrder_IdAndStatus(
            UUID orderId,
            OfferStatus status
    );

    List<RiderOffer> findByOrder_IdOrderByCreatedAtAsc(
            UUID orderId
    );

    @Query("""
            SELECT ro.order.id
            FROM RiderOffer ro
            WHERE ro.id = :offerId
            """)
    Optional<UUID> findOrderIdByOfferId(
            @Param("offerId") UUID offerId
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT ro
            FROM RiderOffer ro
            WHERE ro.id = :offerId
            """)
    Optional<RiderOffer> findByIdForUpdate(
            @Param("offerId") UUID offerId
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT ro
            FROM RiderOffer ro
            WHERE ro.order.id = :orderId
              AND ro.status = :status
            """)
    Optional<RiderOffer> findByOrderAndStatusForUpdate(
            @Param("orderId") UUID orderId,
            @Param("status") OfferStatus status
    );

    @Query("""
            SELECT DISTINCT ro.rider.id
            FROM RiderOffer ro
            WHERE ro.order.id = :orderId
              AND ro.dispatchRound = :dispatchRound
            """)
    List<UUID> findOfferedRiderIds(
            @Param("orderId") UUID orderId,
            @Param("dispatchRound") int dispatchRound
    );

    @Query(value = """
            SELECT ro.*
            FROM rider_offers ro
            JOIN orders o ON o.id = ro.order_id
            WHERE ro.rider_id = :riderId
              AND ro.status = 'PENDING'
              AND ro.expires_at > clock_timestamp()
              AND o.status = 'READY'
              AND o.rider_id IS NULL
            ORDER BY ro.created_at ASC, ro.id ASC
            """, nativeQuery = true)
    List<RiderOffer> findActiveOffersByRiderId(
            @Param("riderId") UUID riderId
    );

    @Query(value = """
            SELECT id
            FROM rider_offers
            WHERE status = 'PENDING'
              AND expires_at <= clock_timestamp()
            ORDER BY expires_at ASC, id ASC
            LIMIT :batchSize
            """, nativeQuery = true)
    List<UUID> findExpiredPendingOfferIds(
            @Param("batchSize") int batchSize
    );

    @Modifying(flushAutomatically = true)
    @Query(value = """
            UPDATE rider_offers
            SET status = 'ACCEPTED',
                accepted_at = clock_timestamp(),
                resolved_at = clock_timestamp()
            WHERE id = :offerId
              AND rider_id = :riderId
              AND status = 'PENDING'
              AND expires_at > clock_timestamp()
            """, nativeQuery = true)
    int acceptPendingOffer(
            @Param("offerId") UUID offerId,
            @Param("riderId") UUID riderId
    );

    @Modifying(flushAutomatically = true)
    @Query(value = """
            UPDATE rider_offers
            SET status = 'EXPIRED',
                resolved_at = clock_timestamp()
            WHERE id = :offerId
              AND status = 'PENDING'
              AND expires_at <= clock_timestamp()
            """, nativeQuery = true)
    int expirePendingOffer(
            @Param("offerId") UUID offerId
    );

    @Modifying(flushAutomatically = true)
    @Query(value = """
            UPDATE rider_offers
            SET status = 'CANCELLED',
                resolved_at = clock_timestamp()
            WHERE id = :offerId
              AND status = 'PENDING'
            """, nativeQuery = true)
    int cancelPendingOffer(
            @Param("offerId") UUID offerId
    );


    @Query("""
            SELECT ro
            FROM RiderOffer ro
            JOIN FETCH ro.order
            WHERE ro.rider.id = :riderId
              AND ro.status = :status
            """)
    List<RiderOffer> findReservedOffers(
            @Param("riderId") UUID riderId,
            @Param("status") OfferStatus status
    );

}