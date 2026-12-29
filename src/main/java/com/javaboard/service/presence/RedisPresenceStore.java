package com.javaboard.service.presence;

import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Instant;

/**
 * Current visitors in Redis (one sorted set, {@value #KEY}: the visitor keys scored by the time last seen, in epoch
 * milliseconds), for several servers or heavy traffic. Used when {@code javaboard.presence.store=redis}; the server
 * is set with {@code spring.data.redis.*} ({@code SPRING_DATA_REDIS_HOST} and so on).
 */
class RedisPresenceStore implements PresenceStore {

    static final String KEY = "javaboard:presence";

    private final StringRedisTemplate redis;

    RedisPresenceStore(StringRedisTemplate redis) {
        this.redis = redis;
    }

    @Override
    public void touch(String visitorKey, Instant at) {
        redis.opsForZSet().add(KEY, visitorKey, at.toEpochMilli());
    }

    @Override
    public long countSince(Instant since) {
        Long count = redis.opsForZSet().count(KEY, since.toEpochMilli(), Double.POSITIVE_INFINITY);
        return count == null ? 0 : count;
    }

    @Override
    public void removeBefore(Instant before) {
        // Exclusive upper end: a visitor seen exactly at "before" is still counted.
        double end = Math.nextDown((double) before.toEpochMilli());
        redis.opsForZSet().removeRangeByScore(KEY, Double.NEGATIVE_INFINITY, end);
    }
}
