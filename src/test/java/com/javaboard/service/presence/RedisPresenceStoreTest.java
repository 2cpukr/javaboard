package com.javaboard.service.presence;

import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The Redis store's commands on its sorted set (no Redis server in the tests): visitors scored by the time last seen,
 * counted and removed by score.
 */
class RedisPresenceStoreTest {

    @SuppressWarnings("unchecked")
    private final ZSetOperations<String, String> zSet = mock(ZSetOperations.class);
    private final RedisPresenceStore store = store();

    private RedisPresenceStore store() {
        var redis = mock(StringRedisTemplate.class);
        when(redis.opsForZSet()).thenReturn(zSet);
        return new RedisPresenceStore(redis);
    }

    @Test
    void visitorsAreScoredByTheTimeLastSeen() {
        var at = Instant.parse("2026-12-05T10:00:00Z");
        store.touch("abc", at);
        verify(zSet).add(RedisPresenceStore.KEY, "abc", at.toEpochMilli());

        when(zSet.count(RedisPresenceStore.KEY, at.toEpochMilli(), Double.POSITIVE_INFINITY)).thenReturn(3L);
        assertThat(store.countSince(at)).isEqualTo(3);
        when(zSet.count(eq(RedisPresenceStore.KEY), anyDouble(), anyDouble())).thenReturn(null);
        assertThat(store.countSince(at)).isZero();

        store.removeBefore(at);
        verify(zSet).removeRangeByScore(RedisPresenceStore.KEY, Double.NEGATIVE_INFINITY,
                Math.nextDown((double) at.toEpochMilli()));
    }
}
