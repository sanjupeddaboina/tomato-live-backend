package com.tomato.live.location.service;

import com.tomato.live.common.exception.BusinessException;
import com.tomato.live.location.dto.RiderLocation;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.geo.Point;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class LocationStore {

    private static final String GEO_KEY = "riders:geo";
    private static final String LAST_SEEN_KEY = "riders:lastseen";

    private static final List<String> KEYS =
            List.of(GEO_KEY, LAST_SEEN_KEY);

    private static final DefaultRedisScript<Long> UPDATE_SCRIPT =
            new DefaultRedisScript<>("""
                    local time = redis.call('TIME')
                    local now = tonumber(time[1]) * 1000
                        + math.floor(tonumber(time[2]) / 1000)

                    redis.call('GEOADD', KEYS[1],
                        ARGV[1], ARGV[2], ARGV[3])

                    redis.call('ZADD', KEYS[2],
                        now, ARGV[3])

                    return now
                    """, Long.class);

    private static final DefaultRedisScript<Long> SWEEP_SCRIPT =
            new DefaultRedisScript<>("""
                    local time = redis.call('TIME')
                    local now = tonumber(time[1]) * 1000
                        + math.floor(tonumber(time[2]) / 1000)

                    local cutoff = now - tonumber(ARGV[1])

                    local riders = redis.call(
                        'ZRANGEBYSCORE', KEYS[2],
                        '-inf', cutoff, 'LIMIT', 0, 500)

                    for _, rider in ipairs(riders) do
                        redis.call('ZREM', KEYS[1], rider)
                        redis.call('ZREM', KEYS[2], rider)
                    end

                    return #riders
                    """, Long.class);

    private static final DefaultRedisScript<List> NEAREST_SCRIPT =
            new DefaultRedisScript<>("""
                    local time = redis.call('TIME')
                    local now = tonumber(time[1]) * 1000
                        + math.floor(tonumber(time[2]) / 1000)

                    local cutoff = now - tonumber(ARGV[4])

                    local riders = redis.call(
                        'GEOSEARCH', KEYS[1],
                        'FROMLONLAT', ARGV[1], ARGV[2],
                        'BYRADIUS', ARGV[3], 'KM', 'ASC')

                    local online = {}

                    for _, rider in ipairs(riders) do
                        local seen = redis.call(
                            'ZSCORE', KEYS[2], rider)

                        if seen and tonumber(seen) > cutoff then
                            table.insert(online, rider)
                        end
                    end

                    return online
                    """, List.class);

    private static final DefaultRedisScript<List> READ_SCRIPT =
            new DefaultRedisScript<>("""
                    local time = redis.call('TIME')
                    local now = tonumber(time[1]) * 1000
                        + math.floor(tonumber(time[2]) / 1000)

                    local seen = redis.call(
                        'ZSCORE', KEYS[2], ARGV[1])

                    if not seen or
                        tonumber(seen) <= now - tonumber(ARGV[2])
                    then
                        return {}
                    end

                    local position = redis.call(
                        'GEOPOS', KEYS[1], ARGV[1])

                    if not position[1] then
                        return {}
                    end

                    return {
                        position[1][1],
                        position[1][2],
                        seen
                    }
                    """, List.class);

    private final StringRedisTemplate redisTemplate;
    private final long offlineMillis;
    private final double searchRadiusKm;

    public LocationStore(
            StringRedisTemplate redisTemplate,
            @Value("${tomato.dispatch.rider-offline-seconds:60}")
            long offlineSeconds,
            @Value("${tomato.dispatch.search-radius-km:5}")
            double searchRadiusKm
    ) {
        if (offlineSeconds <= 0
                || !Double.isFinite(searchRadiusKm)
                || searchRadiusKm <= 0) {
            throw new IllegalArgumentException(
                    "Invalid rider location configuration");
        }

        this.redisTemplate = redisTemplate;
        this.offlineMillis = Math.multiplyExact(
                offlineSeconds, 1000L);
        this.searchRadiusKm = searchRadiusKm;
    }

    public void updateLocation(
            UUID riderId,
            double lat,
            double lng
    ) {
        validateCoordinates(lat, lng);

        redisTemplate.execute(
                UPDATE_SCRIPT,
                KEYS,
                Double.toString(lng),
                Double.toString(lat),
                riderId.toString()
        );
    }

    public List<UUID> findNearestOnlineRiders(
            double lat,
            double lng
    ) {
        validateCoordinates(lat, lng);

        List<?> result = redisTemplate.execute(
                NEAREST_SCRIPT,
                KEYS,
                Double.toString(lng),
                Double.toString(lat),
                Double.toString(searchRadiusKm),
                Long.toString(offlineMillis)
        );

        if (result == null) {
            return List.of();
        }

        return result.stream()
                .map(Object::toString)
                .map(UUID::fromString)
                .toList();
    }

    public Optional<RiderLocation> getLocation(UUID riderId) {

        List<?> result = redisTemplate.execute(
                READ_SCRIPT,
                KEYS,
                riderId.toString(),
                Long.toString(offlineMillis)
        );

        if (result == null || result.size() != 3) {
            return Optional.empty();
        }

        Point position = new Point(
                Double.parseDouble(result.get(0).toString()),
                Double.parseDouble(result.get(1).toString())
        );

        long lastSeen = Long.parseLong(
                result.get(2).toString());

        return Optional.of(new RiderLocation(
                riderId,
                position.getY(),
                position.getX(),
                Instant.ofEpochMilli(lastSeen)
        ));
    }

    public boolean isOnline(UUID riderId) {
        return getLocation(riderId).isPresent();
    }

    public long removeOfflineRiders() {

        Long removed = redisTemplate.execute(
                SWEEP_SCRIPT,
                KEYS,
                Long.toString(offlineMillis)
        );

        return removed == null ? 0 : removed;
    }

    private void validateCoordinates(double lat, double lng) {

        if (!Double.isFinite(lat)
                || !Double.isFinite(lng)
                || lat < -85.05112878
                || lat > 85.05112878
                || lng < -180
                || lng > 180) {

            throw new BusinessException(
                    "INVALID_COORDINATES",
                    "Invalid latitude or longitude"
            );
        }
    }
}