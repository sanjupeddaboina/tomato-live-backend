package com.tomato.live.ratelimit.service;

import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class RateLimitService {

    private static final String KEY_PREFIX =
            "tomato:rate-limit:v1:";

    private static final DefaultRedisScript<Long> RATE_LIMIT_SCRIPT =
            new DefaultRedisScript<>("""
                    local current = redis.call('GET', KEYS[1])
                    local limit = tonumber(ARGV[1])
                    local window = tonumber(ARGV[2])

                    if not current then
                        redis.call('SET', KEYS[1], 1, 'EX', window)
                        return 0
                    end

                    if tonumber(current) >= limit then
                        local ttl = redis.call('TTL', KEYS[1])

                        if ttl < 0 then
                            redis.call('EXPIRE', KEYS[1], window)
                            ttl = window
                        end

                        return math.max(ttl, 1)
                    end

                    redis.call('INCR', KEYS[1])

                    if redis.call('TTL', KEYS[1]) < 0 then
                        redis.call('EXPIRE', KEYS[1], window)
                    end

                    return 0
                    """, Long.class);

    private final StringRedisTemplate redisTemplate;

    public RateLimitDecision check(
            String bucket,
            String identity,
            int limit,
            int windowSeconds) {

        if (limit < 1 || windowSeconds < 1) {
            throw new IllegalArgumentException(
                    "Rate limit and window must be positive"
            );
        }

        String key = KEY_PREFIX + bucket + ":" + identity;

        Long retryAfter = redisTemplate.execute(
                RATE_LIMIT_SCRIPT,
                List.of(key),
                String.valueOf(limit),
                String.valueOf(windowSeconds)
        );

        if (retryAfter == null || retryAfter < 0) {
            throw new IllegalStateException(
                    "Redis returned an invalid rate limit result"
            );
        }

        return new RateLimitDecision(
                retryAfter == 0,
                retryAfter
        );
    }

    public record RateLimitDecision(
            boolean allowed,
            long retryAfterSeconds
    ) {
    }
}