package com.javaboard.service.presence;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Instant;

/**
 * Current visitors in Redis (one sorted set, {@value #KEY}: the visitor keys scored by the time last seen, in epoch
 * milliseconds), for several servers or heavy traffic. Used when {@code javaboard.presence.store=redis}; the server
 * is set with {@code spring.data.redis.*} ({@code SPRING_DATA_REDIS_HOST} and so on).
 */
@Component
@ConditionalOnProperty(name = "javaboard.presence.store", havingValue = "redis")
class RedisPresenceStore implements PresenceStore {

    static final String KEY = "javaboard:presence";
    /** The members among {@link #KEY}, kept the same way so they can be counted on their own. */
    static final String MEMBERS_KEY = "javaboard:presence:members";

    private final StringRedisTemplate redis;

    RedisPresenceStore(StringRedisTemplate redis) {
        this.redis = redis;
    }

    @Override
    public void touch(String visitorKey, Instant at) {
        redis.opsForZSet().add(KEY, visitorKey, at.toEpochMilli());
        if (PresenceStore.member(visitorKey)) {
            redis.opsForZSet().add(MEMBERS_KEY, visitorKey, at.toEpochMilli());
        }
    }

    @Override
    public Count countWithMembersSince(Instant since) {
        return new Count(count(KEY, since), count(MEMBERS_KEY, since));
    }

    private long count(String key, Instant since) {
        Long count = redis.opsForZSet().count(key, since.toEpochMilli(), Double.POSITIVE_INFINITY);
        return count == null ? 0 : count;
    }

    @Override
    public void removeBefore(Instant before) {
        // Exclusive upper end: a visitor seen exactly at "before" is still counted.
        double end = Math.nextDown((double) before.toEpochMilli());
        redis.opsForZSet().removeRangeByScore(KEY, Double.NEGATIVE_INFINITY, end);
        redis.opsForZSet().removeRangeByScore(MEMBERS_KEY, Double.NEGATIVE_INFINITY, end);
    }
}
