
package com.tomato.live.dispatch.service;

import com.tomato.live.actor.enums.Role;
import com.tomato.live.auth.security.AuthenticatedActor;
import com.tomato.live.auth.security.AuthenticatedActorProvider;
import com.tomato.live.dispatch.scheduler.DispatchRecoveryScheduler;
import com.tomato.live.dispatch.scheduler.OutboxScheduler;
import com.tomato.live.location.service.LocationStore;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.function.IntConsumer;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@SpringBootTest(properties = {
        "spring.rabbitmq.listener.simple.auto-startup=false"
})
class DispatchConcurrencyIntegrationTest {

    @Autowired
    private DispatchService dispatchService;

    @Autowired
    private OfferService offerService;

    @Autowired
    private LocationStore locationStore;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private StringRedisTemplate redisTemplate;

    @MockitoBean
    private AuthenticatedActorProvider actorProvider;

    @MockitoBean
    private OutboxScheduler outboxScheduler;

    @MockitoBean
    private DispatchRecoveryScheduler recoveryScheduler;

    @MockitoBean
    private OutboxService outboxService;

    private final List<UUID> orderIds = new ArrayList<>();
    private final List<UUID> userIds = new ArrayList<>();

    private UUID customerId;
    private UUID restaurantId;
    private UUID riderId;
    private UUID riderUserId;

    private static final double LAT = 17.4483;
    private static final double LNG = 78.3915;

    @DynamicPropertySource
    static void configureProperties(
            DynamicPropertyRegistry registry
    ) {

        String jwtSecret = Base64.getEncoder()
                .encodeToString(new byte[32]);

        registry.add(
                "tomato.jwt.secret",
                () -> jwtSecret
        );

        registry.add(
                "tomato.payment.webhook-secret",
                () -> "local-payment-test-secret"
        );

        registry.add(
                "spring.data.redis.database",
                () -> 14
        );

        registry.add(
                "tomato.dispatch.rider-offline-seconds",
                () -> 60
        );

        registry.add(
                "tomato.dispatch.search-radius-km",
                () -> 5
        );

        registry.add(
                "tomato.dispatch.offer-timeout-seconds",
                () -> 30
        );
    }

    @BeforeEach
    void setup() {

        customerId = createUser("CUSTOMER");

        UUID restaurantUserId =
                createUser("RESTAURANT");

        riderUserId = createUser("RIDER");

        restaurantId = UUID.randomUUID();
        riderId = UUID.randomUUID();

        jdbcTemplate.update("""
                INSERT INTO restaurants (
                    id, user_id, name,
                    latitude, longitude,
                    created_at, updated_at
                )
                VALUES (?, ?, ?, ?, ?,
                        clock_timestamp(),
                        clock_timestamp())
                """,
                restaurantId,
                restaurantUserId,
                "Concurrency Test Restaurant",
                LAT,
                LNG
        );

        jdbcTemplate.update("""
                INSERT INTO riders (
                    id, user_id, capacity,
                    active_load, created_at, updated_at
                )
                VALUES (?, ?, 2, 0,
                        clock_timestamp(),
                        clock_timestamp())
                """,
                riderId,
                riderUserId
        );

        locationStore.updateLocation(
                riderId, LAT, LNG
        );

        when(actorProvider.getCurrentActor())
                .thenReturn(
                        new AuthenticatedActor(
                                riderUserId,
                                riderId,
                                Role.RIDER
                        )
                );
    }

    // T6.1: Concurrent dispatch of the same order.

    @Test
    void shouldCreateOnlyOnePendingOffer() throws Exception {

        UUID orderId = createReadyOrder();

        runConcurrently(
                20,
                index -> dispatchService.dispatchOrder(orderId)
        );

        assertEquals(
                1,
                count("""
                        SELECT COUNT(*)
                        FROM rider_offers
                        WHERE order_id = ?
                          AND status = 'PENDING'
                        """, orderId)
        );

        assertEquals(
                1,
                count("""
                        SELECT COUNT(*)
                        FROM rider_offers
                        WHERE order_id = ?
                        """, orderId)
        );

        assertEquals(
                1,
                getActiveLoad()
        );

        assertEquals(
                1,
                count("""
                        SELECT COUNT(*)
                        FROM order_events
                        WHERE order_id = ?
                          AND event_type = 'RIDER_OFFER_CREATED'
                        """, orderId)
        );
    }

    // T6.2: Concurrent acceptance of the same offer.

    @Test
    void shouldAssignRiderOnlyOnce() throws Exception {

        UUID orderId = createReadyOrder();

        dispatchService.dispatchOrder(orderId);

        UUID offerId = jdbcTemplate.queryForObject("""
                SELECT id
                FROM rider_offers
                WHERE order_id = ?
                  AND status = 'PENDING'
                """,
                UUID.class,
                orderId
        );

        assertNotNull(offerId);

        runConcurrently(
                20,
                index -> {
                    var response = offerService.acceptOffer(
                            riderId,
                            offerId
                    );

                    assertEquals(
                            "ACCEPTED",
                            response.status()
                    );
                }
        );

        UUID assignedRider = jdbcTemplate.queryForObject("""
                SELECT rider_id
                FROM orders
                WHERE id = ?
                """,
                UUID.class,
                orderId
        );

        assertEquals(riderId, assignedRider);

        assertEquals(
                1,
                count("""
                        SELECT COUNT(*)
                        FROM rider_offers
                        WHERE order_id = ?
                          AND status = 'ACCEPTED'
                        """, orderId)
        );

        assertEquals(
                1,
                count("""
                        SELECT COUNT(*)
                        FROM order_events
                        WHERE order_id = ?
                          AND event_type = 'RIDER_ASSIGNED'
                        """, orderId)
        );

        assertEquals(
                0,
                count("""
                        SELECT COUNT(*)
                        FROM rider_offers
                        WHERE order_id = ?
                          AND status = 'PENDING'
                        """, orderId)
        );

        // Acceptance must not reserve capacity again.
        assertEquals(1, getActiveLoad());
    }

    // T6.3: Multiple orders competing for rider capacity.

    @Test
    void shouldNeverExceedRiderCapacity() throws Exception {

        List<UUID> competingOrders = new ArrayList<>();

        for (int i = 0; i < 10; i++) {
            competingOrders.add(createReadyOrder());
        }

        // Stage 1: Concurrent initial dispatch attempts.
        runConcurrently(
                10,
                index -> dispatchService.dispatchOrder(
                        competingOrders.get(index)
                )
        );

        int initialActiveLoad = getActiveLoad();

        assertTrue(initialActiveLoad >= 1);
        assertTrue(initialActiveLoad <= 2);

        assertEquals(
                initialActiveLoad,
                count("""
                    SELECT COUNT(*)
                    FROM rider_offers
                    WHERE rider_id = ?
                      AND status = 'PENDING'
                    """, riderId)
        );

        // Stage 2: Make scheduled retries eligible.
        // The test controls retry timing because background
        // dispatch processing is disabled or mocked.
        for (UUID orderId : competingOrders) {

            jdbcTemplate.update("""
                UPDATE orders
                SET next_dispatch_at = clock_timestamp()
                WHERE id = ?
                  AND status = 'READY'
                  AND rider_id IS NULL
                  AND next_dispatch_at IS NOT NULL
                """, orderId);
        }

        // Execute eligible retries sequentially so that
        // temporary row-lock contention cannot hide
        // unused rider capacity.
        for (UUID orderId : competingOrders) {

            dispatchService.dispatchOrder(orderId);

            int currentLoad = getActiveLoad();

            assertTrue(currentLoad >= 0);
            assertTrue(currentLoad <= 2);

            assertEquals(
                    currentLoad,
                    count("""
                        SELECT COUNT(*)
                        FROM rider_offers
                        WHERE rider_id = ?
                          AND status = 'PENDING'
                        """, riderId)
            );
        }

        // Stage 3: Verify final capacity utilization.
        int activeLoad = getActiveLoad();

        assertEquals(2, activeLoad);

        assertEquals(
                2,
                count("""
                    SELECT COUNT(*)
                    FROM rider_offers
                    WHERE rider_id = ?
                      AND status = 'PENDING'
                    """, riderId)
        );

        int waitingOrders = 0;

        for (UUID orderId : competingOrders) {

            waitingOrders += count("""
                SELECT COUNT(*)
                FROM orders
                WHERE id = ?
                  AND status = 'READY'
                  AND rider_id IS NULL
                  AND next_dispatch_at IS NOT NULL
                """, orderId);
        }

        assertEquals(8, waitingOrders);
    }

    private UUID createUser(String role) {

        UUID userId = UUID.randomUUID();

        userIds.add(userId);

        String phoneNumber;

        do {
            phoneNumber = "9" + ThreadLocalRandom.current()
                    .nextInt(100000000, 1000000000);
        } while (count("""
                SELECT COUNT(*)
                FROM users
                WHERE phone_number = ?
                """, phoneNumber) > 0);

        jdbcTemplate.update("""
                INSERT INTO users (
                    id, name, email,
                    phone_number, password_hash,
                    role, created_at, updated_at
                )
                VALUES (?, ?, ?, ?, ?, ?,
                        clock_timestamp(),
                        clock_timestamp())
                """,
                userId,
                "Concurrency Test " + role,
                userId + "@concurrency.test",
                phoneNumber,
                "unused-test-password-hash",
                role
        );

        return userId;
    }

    private UUID createReadyOrder() {

        UUID orderId = UUID.randomUUID();

        orderIds.add(orderId);

        jdbcTemplate.update("""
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
                    paid_at,
                    promised_at,
                    next_dispatch_at,
                    created_at,
                    updated_at,
                    version
                )
                VALUES (
                    ?, ?, ?, 'READY',
                    540.00, ?, ?, ?, ?,
                    0, false,
                    clock_timestamp(),
                    clock_timestamp() + INTERVAL '60 minutes',
                    clock_timestamp(),
                    clock_timestamp(),
                    clock_timestamp(),
                    0
                )
                """,
                orderId,
                customerId,
                restaurantId,
                LAT + 0.005,
                LNG + 0.005,
                "concurrency-" + orderId,
                "a".repeat(64)
        );

        return orderId;
    }

    private int getActiveLoad() {

        return jdbcTemplate.queryForObject("""
                SELECT active_load
                FROM riders
                WHERE id = ?
                """,
                Integer.class,
                riderId
        );
    }

    private int count(String sql, Object... args) {

        Integer result = jdbcTemplate.queryForObject(
                sql,
                Integer.class,
                args
        );

        return result == null ? 0 : result;
    }

    private void runConcurrently(
            int threadCount,
            IntConsumer operation
    ) throws Exception {

        ExecutorService executor =
                Executors.newFixedThreadPool(threadCount);

        CountDownLatch ready =
                new CountDownLatch(threadCount);

        CountDownLatch start =
                new CountDownLatch(1);

        List<Future<?>> futures = new ArrayList<>();

        try {

            for (int i = 0; i < threadCount; i++) {

                final int index = i;

                futures.add(executor.submit(() -> {

                    ready.countDown();

                    if (!start.await(
                            10, TimeUnit.SECONDS
                    )) {
                        throw new IllegalStateException(
                                "Concurrent start timed out"
                        );
                    }

                    operation.accept(index);

                    return null;
                }));
            }

            assertTrue(
                    ready.await(10, TimeUnit.SECONDS),
                    "Not all worker threads became ready"
            );

            start.countDown();

            for (Future<?> future : futures) {
                future.get(30, TimeUnit.SECONDS);
            }

        } finally {

            start.countDown();

            executor.shutdownNow();

            assertTrue(
                    executor.awaitTermination(
                            30, TimeUnit.SECONDS
                    ),
                    "Worker threads did not terminate"
            );
        }
    }

    @AfterEach
    void cleanup() {

        if (riderId != null) {

            redisTemplate.opsForZSet().remove(
                    "riders:geo",
                    riderId.toString()
            );

            redisTemplate.opsForZSet().remove(
                    "riders:lastseen",
                    riderId.toString()
            );
        }

        for (UUID orderId : orderIds) {

            jdbcTemplate.update(
                    "DELETE FROM order_events WHERE order_id = ?",
                    orderId
            );

            jdbcTemplate.update(
                    "DELETE FROM rider_offers WHERE order_id = ?",
                    orderId
            );

            jdbcTemplate.update(
                    "DELETE FROM order_items WHERE order_id = ?",
                    orderId
            );

            jdbcTemplate.update(
                    "DELETE FROM orders WHERE id = ?",
                    orderId
            );
        }

        if (riderId != null) {

            jdbcTemplate.update(
                    "DELETE FROM riders WHERE id = ?",
                    riderId
            );
        }

        if (restaurantId != null) {

            jdbcTemplate.update(
                    "DELETE FROM restaurants WHERE id = ?",
                    restaurantId
            );
        }

        for (UUID userId : userIds) {

            jdbcTemplate.update(
                    "DELETE FROM users WHERE id = ?",
                    userId
            );
        }
    }
}
