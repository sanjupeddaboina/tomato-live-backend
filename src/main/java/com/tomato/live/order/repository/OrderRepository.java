package com.tomato.live.order.repository;

import com.tomato.live.order.entity.Order;
import com.tomato.live.order.enums.OrderStatus;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface OrderRepository
        extends JpaRepository<Order, UUID> {

    Optional<Order> findByCustomer_IdAndIdempotencyKey(
            UUID customerId,
            String idempotencyKey
    );

    // Retrieve a specific order belonging to a customer.
    Optional<Order> findByIdAndCustomer_Id(
            UUID orderId,
            UUID customerId
    );

    // Retrieve a bounded list of recent customer orders.
    List<Order> findTop20ByCustomer_IdOrderByCreatedAtDescIdDesc(
            UUID customerId
    );

    List<Order> findByCustomer_IdOrderByCreatedAtDesc(
            UUID customerId
    );

    List<Order> findByRestaurant_IdAndStatus(
            UUID restaurantId,
            OrderStatus status
    );

    List<Order> findByRider_IdAndStatusIn(
            UUID riderId,
            Collection<OrderStatus> statuses
    );

    List<Order> findByStatus(OrderStatus status);

    // Retrieve only active order IDs assigned to a rider.
    @Query("""
            SELECT o.id
            FROM Order o
            WHERE o.rider.id = :riderId
              AND o.status IN :statuses
            """)
    List<UUID> findActiveOrderIdsByRiderId(
            @Param("riderId") UUID riderId,
            @Param("statuses") Collection<OrderStatus> statuses
    );

    // Acquire a pessimistic write lock on the order.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT o
            FROM Order o
            WHERE o.id = :orderId
            """)
    Optional<Order> findByIdForUpdate(
            @Param("orderId") UUID orderId
    );

    // Atomically create an order using its idempotency key.
    @Modifying
    @Query(value = """
            INSERT INTO orders (
                id,
                customer_id,
                restaurant_id,
                status,
                total,
                drop_lat,
                drop_lng,
                idempotency_key,
                request_hash,
                dispatch_round,
                refund_required,
                promised_at,
                created_at,
                updated_at,
                version
            )
            VALUES (
                :id,
                :customerId,
                :restaurantId,
                'PLACED',
                :total,
                :dropLat,
                :dropLng,
                :idempotencyKey,
                :requestHash,
                0,
                FALSE,
                :promisedAt,
                :createdAt,
                :createdAt,
                0
            )
            ON CONFLICT (customer_id, idempotency_key)
            DO NOTHING
            """, nativeQuery = true)
    int insertOrderIfAbsent(
            @Param("id") UUID id,
            @Param("customerId") UUID customerId,
            @Param("restaurantId") UUID restaurantId,
            @Param("total") BigDecimal total,
            @Param("dropLat") double dropLat,
            @Param("dropLng") double dropLng,
            @Param("idempotencyKey") String idempotencyKey,
            @Param("requestHash") String requestHash,
            @Param("promisedAt") Instant promisedAt,
            @Param("createdAt") Instant createdAt
    );

    // Find READY orders eligible for dispatch recovery.
    @Query(value = """
            SELECT o.id
            FROM orders o
            WHERE o.status = 'READY'
              AND o.rider_id IS NULL
              AND (
                  o.next_dispatch_at IS NULL
                  OR o.next_dispatch_at <= clock_timestamp()
              )
              AND NOT EXISTS (
                  SELECT 1
                  FROM rider_offers ro
                  WHERE ro.order_id = o.id
                    AND ro.status = 'PENDING'
              )
            ORDER BY o.created_at ASC, o.id ASC
            LIMIT :batchSize
            """, nativeQuery = true)
    List<UUID> findDispatchableOrderIds(
            @Param("batchSize") int batchSize
    );

    // Authoritative database time for dispatch decisions.
    @Query(value = """
            SELECT clock_timestamp()
            """, nativeQuery = true)
    Instant getDatabaseTime();

    List<Order> findByCreatedAtGreaterThanEqualAndCreatedAtLessThanOrderByCreatedAtAscIdAsc(
            Instant from,
            Instant to
    );

    // Count paid orders waiting for dispatch
// within the local restaurant delivery area.
    @Query(value = """
        SELECT COUNT(*)
        FROM orders o
        JOIN restaurants r
          ON r.id = o.restaurant_id
        WHERE o.status = 'READY'
          AND o.paid_at IS NOT NULL
          AND o.rider_id IS NULL
          AND NOT EXISTS (
              SELECT 1
              FROM rider_offers ro
              WHERE ro.order_id = o.id
                AND ro.status = 'PENDING'
          )
          AND (
              6371.0 * 2.0 * ASIN(
                  SQRT(
                      LEAST(
                          1.0,
                          POWER(
                              SIN(RADIANS(
                                  r.latitude - :latitude
                              ) / 2.0), 2
                          )
                          + COS(RADIANS(:latitude))
                          * COS(RADIANS(r.latitude))
                          * POWER(
                              SIN(RADIANS(
                                  r.longitude - :longitude
                              ) / 2.0), 2
                          )
                      )
                  )
              )
          ) <= :radiusKm
        """, nativeQuery = true)
    long countLocalWaitingOrders(
            @Param("latitude") double latitude,
            @Param("longitude") double longitude,
            @Param("radiusKm") double radiusKm
    );
}