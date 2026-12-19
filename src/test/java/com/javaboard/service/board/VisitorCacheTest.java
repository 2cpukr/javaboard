package com.javaboard.service.board;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

class VisitorCacheTest {

    @Test
    void keepsWhatVisitorsSeeForAFewSecondsPerKindAndParts() {
        var cache = new VisitorCache(Duration.ofMinutes(1));
        var loads = new AtomicInteger();
        assertThat(cache.<Integer>get("list", loads::incrementAndGet, 1L, 1)).isEqualTo(1);
        assertThat(cache.<Integer>get("list", loads::incrementAndGet, 1L, 1)).as("kept").isEqualTo(1);
        assertThat(cache.<Integer>get("list", loads::incrementAndGet, 1L, 2)).as("another page").isEqualTo(2);
        assertThat(cache.<Integer>get("comments", loads::incrementAndGet, 1L, 1)).as("another kind").isEqualTo(3);
    }

    @Test
    void zeroReadsEveryTime() {
        var cache = new VisitorCache(Duration.ZERO);
        var loads = new AtomicInteger();
        cache.get("post", loads::incrementAndGet, 7L);
        cache.get("post", loads::incrementAndGet, 7L);
        assertThat(loads).hasValue(2);
    }
}
