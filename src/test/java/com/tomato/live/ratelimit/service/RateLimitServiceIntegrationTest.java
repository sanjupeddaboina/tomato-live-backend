package com.tomato.live.ratelimit.service;

import com.tomato.live.ratelimit.service.RateLimitService.RateLimitDecision;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class RateLimitServiceIntegrationTest {

    private static final String BUCKET = "integration-test";

    private static final String KEY_PREFIX =
            "tomato:rate-limit:v1:";

    private static LettuceConnectionFactory connectionFactory;

    private static StringRedisTemplate redisTemplate;

    private static RateLimitService rateLimitService;

    @BeforeAll
    static void setUp() {

        String redisHost = System.getenv()
                .getOrDefault("REDIS_HOST", "localhost");

        int redisPort = Integer.parseInt(
                System.getenv()
                        .getOrDefault("REDIS_PORT", "6379")
        );

        RedisStandaloneConfiguration configuration =
                new RedisStandaloneConfiguration(
                        redisHost,
                        redisPort
                );

        configuration.setDatabase(13);

        connectionFactory =
                new LettuceConnectionFactory(configuration);

        connectionFactory.afterPropertiesSet();

        connectionFactory.start();

        redisTemplate =
                new StringRedisTemplate(connectionFactory);

        redisTemplate.afterPropertiesSet();

        rateLimitService =
                new RateLimitService(redisTemplate);
    }

    @AfterAll
    static void tearDown() {

        if (connectionFactory != null) {
            connectionFactory.destroy();
        }
    }

    @Test
    void shouldAllowRequestsWithinLimitAndRejectExcess() {

        String identity = UUID.randomUUID().toString();

        try {

            for (int i = 0; i < 5; i++) {

                RateLimitDecision decision =
                        rateLimitService.check(
                                BUCKET,
                                identity,
                                5,
                                60
                        );

                assertTrue(decision.allowed());

                assertEquals(
                        0,
                        decision.retryAfterSeconds()
                );
            }

            RateLimitDecision rejected =
                    rateLimitService.check(
                            BUCKET,
                            identity,
                            5,
                            60
                    );

            assertFalse(rejected.allowed());

            assertTrue(
                    rejected.retryAfterSeconds() > 0
            );

            assertTrue(
                    rejected.retryAfterSeconds() <= 60
            );

        } finally {

            deleteCounter(identity);
        }
    }

    @Test
    void shouldMaintainIndependentIdentityCounters() {

        String first = UUID.randomUUID().toString();
        String second = UUID.randomUUID().toString();

        try {

            assertTrue(
                    rateLimitService.check(
                            BUCKET,
                            first,
                            1,
                            60
                    ).allowed()
            );

            assertFalse(
                    rateLimitService.check(
                            BUCKET,
                            first,
                            1,
                            60
                    ).allowed()
            );

            assertTrue(
                    rateLimitService.check(
                            BUCKET,
                            second,
                            1,
                            60
                    ).allowed()
            );

        } finally {

            deleteCounter(first);
            deleteCounter(second);
        }
    }

    @Test
    void shouldAllowRequestsAfterWindowExpires()
            throws InterruptedException {

        String identity = UUID.randomUUID().toString();

        try {

            assertTrue(
                    rateLimitService.check(
                            BUCKET,
                            identity,
                            1,
                            2
                    ).allowed()
            );

            assertFalse(
                    rateLimitService.check(
                            BUCKET,
                            identity,
                            1,
                            2
                    ).allowed()
            );

            String key =
                    KEY_PREFIX + BUCKET + ":" + identity;

            long deadline = System.nanoTime()
                    + TimeUnit.SECONDS.toNanos(5);

            while (Boolean.TRUE.equals(
                    redisTemplate.hasKey(key))
                    && System.nanoTime() < deadline) {

                Thread.sleep(100);
            }

            assertFalse(
                    Boolean.TRUE.equals(
                            redisTemplate.hasKey(key)
                    )
            );

            assertTrue(
                    rateLimitService.check(
                            BUCKET,
                            identity,
                            1,
                            2
                    ).allowed()
            );

        } finally {

            deleteCounter(identity);
        }
    }

    @Test
    void shouldEnforceExactLimitUnderConcurrentRequests()
            throws Exception {

        String identity = UUID.randomUUID().toString();

        int totalRequests = 100;
        int limit = 20;

        ExecutorService executor =
                Executors.newFixedThreadPool(20);

        CountDownLatch startSignal =
                new CountDownLatch(1);

        List<Future<RateLimitDecision>> futures =
                new ArrayList<>();

        try {

            for (int i = 0; i < totalRequests; i++) {

                futures.add(executor.submit(() -> {

                    startSignal.await();

                    return rateLimitService.check(
                            BUCKET,
                            identity,
                            limit,
                            60
                    );
                }));
            }

            startSignal.countDown();

            int allowed = 0;
            int rejected = 0;

            for (Future<RateLimitDecision> future : futures) {

                RateLimitDecision decision =
                        future.get(15, TimeUnit.SECONDS);

                if (decision.allowed()) {

                    allowed++;

                } else {

                    rejected++;

                    assertTrue(
                            decision.retryAfterSeconds() > 0
                    );
                }
            }

            assertEquals(limit, allowed);

            assertEquals(
                    totalRequests - limit,
                    rejected
            );

        } finally {

            executor.shutdownNow();

            executor.awaitTermination(
                    10,
                    TimeUnit.SECONDS
            );

            deleteCounter(identity);
        }
    }

    private void deleteCounter(String identity) {

        redisTemplate.delete(
                KEY_PREFIX + BUCKET + ":" + identity
        );
    }
}