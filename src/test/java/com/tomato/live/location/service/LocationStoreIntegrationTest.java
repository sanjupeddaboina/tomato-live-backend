package com.tomato.live.location.service;

import com.tomato.live.location.dto.RiderLocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class LocationStoreIntegrationTest {

    private static final String GEO_KEY = "riders:geo";
    private static final String LAST_SEEN_KEY = "riders:lastseen";

    private final UUID rider1 = UUID.randomUUID();
    private final UUID rider2 = UUID.randomUUID();
    private final UUID rider3 = UUID.randomUUID();

    @Autowired
    private LocationStore locationStore;

    @Autowired
    private StringRedisTemplate redisTemplate;

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {

        String jwtSecret = Base64.getEncoder()
                .encodeToString(new byte[32]);

        registry.add("tomato.jwt.secret", () -> jwtSecret);

        registry.add(
                "tomato.payment.webhook-secret",
                () -> "local-payment-test-secret"
        );

        registry.add(
                "spring.data.redis.database",
                () -> 15
        );

        registry.add(
                "tomato.dispatch.rider-offline-seconds",
                () -> 60
        );

        registry.add(
                "tomato.dispatch.search-radius-km",
                () -> 5
        );
    }

    @AfterEach
    void cleanup() {

        for (UUID riderId : List.of(rider1, rider2, rider3)) {

            redisTemplate.opsForZSet()
                    .remove(GEO_KEY, riderId.toString());

            redisTemplate.opsForZSet()
                    .remove(LAST_SEEN_KEY, riderId.toString());
        }
    }

    @Test
    void shouldStoreAndRetrieveRiderLocation() {

        locationStore.updateLocation(
                rider1, 17.4483, 78.3915
        );

        RiderLocation location = locationStore
                .getLocation(rider1)
                .orElseThrow();

        assertEquals(rider1, location.riderId());

        assertEquals(17.4483, location.lat(), 0.00001);
        assertEquals(78.3915, location.lng(), 0.00001);

        assertNotNull(location.lastSeen());

        assertTrue(locationStore.isOnline(rider1));
    }

    @Test
    void shouldUpdateExistingRiderLocation() {

        locationStore.updateLocation(
                rider1, 17.4483, 78.3915
        );

        locationStore.updateLocation(
                rider1, 17.4490, 78.3920
        );

        RiderLocation location = locationStore
                .getLocation(rider1)
                .orElseThrow();

        assertEquals(17.4490, location.lat(), 0.00001);
        assertEquals(78.3920, location.lng(), 0.00001);
    }

    @Test
    void shouldReturnNearestRidersInDistanceOrder() {

        locationStore.updateLocation(
                rider1, 17.4483, 78.3915
        );

        locationStore.updateLocation(
                rider2, 17.4583, 78.3915
        );

        locationStore.updateLocation(
                rider3, 18.4483, 78.3915
        );

        List<UUID> nearestRiders =
                locationStore.findNearestOnlineRiders(
                        17.4483, 78.3915
                );

        assertTrue(nearestRiders.contains(rider1));
        assertTrue(nearestRiders.contains(rider2));

        assertFalse(nearestRiders.contains(rider3));

        assertTrue(
                nearestRiders.indexOf(rider1)
                        < nearestRiders.indexOf(rider2)
        );
    }

    @Test
    void shouldReturnEmptyLocationForUnknownRider() {

        assertTrue(
                locationStore.getLocation(rider1).isEmpty()
        );

        assertFalse(locationStore.isOnline(rider1));
    }

    @Test
    void shouldExcludeStaleRiderFromNearestSearch() {

        locationStore.updateLocation(
                rider1, 17.4483, 78.3915
        );

        locationStore.updateLocation(
                rider2, 17.4490, 78.3920
        );

        markRiderAsStale(rider1);

        List<UUID> nearestRiders =
                locationStore.findNearestOnlineRiders(
                        17.4483, 78.3915
                );

        assertFalse(nearestRiders.contains(rider1));
        assertTrue(nearestRiders.contains(rider2));

        assertFalse(locationStore.isOnline(rider1));
    }

    @Test
    void shouldRemoveOfflineRiderFromRedis() {

        locationStore.updateLocation(
                rider1, 17.4483, 78.3915
        );

        markRiderAsStale(rider1);

        locationStore.removeOfflineRiders();

        assertNull(
                redisTemplate.opsForZSet()
                        .score(GEO_KEY, rider1.toString())
        );

        assertNull(
                redisTemplate.opsForZSet()
                        .score(LAST_SEEN_KEY, rider1.toString())
        );

        assertFalse(locationStore.isOnline(rider1));
    }

    @Test
    void shouldBringOfflineRiderBackOnline() {

        locationStore.updateLocation(
                rider1, 17.4483, 78.3915
        );

        markRiderAsStale(rider1);

        locationStore.removeOfflineRiders();

        assertFalse(locationStore.isOnline(rider1));

        locationStore.updateLocation(
                rider1, 17.4490, 78.3920
        );

        assertTrue(locationStore.isOnline(rider1));

        assertTrue(
                locationStore.getLocation(rider1).isPresent()
        );
    }

    private void markRiderAsStale(UUID riderId) {

        long staleTimestamp = Instant.now()
                .minusSeconds(120)
                .toEpochMilli();

        redisTemplate.opsForZSet().add(
                LAST_SEEN_KEY,
                riderId.toString(),
                staleTimestamp
        );
    }
}