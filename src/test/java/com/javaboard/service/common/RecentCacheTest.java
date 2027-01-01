package com.javaboard.service.common;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

/** Recent entries are reused for their time to live; the least recently used go past the size. */
class RecentCacheTest {

    @Test
    void keepsTheMostRecentlyUsedForTheirTimeToLive() throws Exception {
        var cache = new RecentCache<String, Integer>(2, Duration.ofMillis(200));
        cache.put("a", 1);
        cache.put("b", 2);
        assertThat(cache.get("a")).contains(1);
        cache.put("c", 3);
        // "b" was used least recently.
        assertThat(cache.get("b")).isEmpty();
        assertThat(cache.get("a")).contains(1);
        Thread.sleep(250);
        assertThat(cache.get("a")).isEmpty();
    }

    @Test
    void aZeroTimeToLiveKeepsNothing() {
        var cache = new RecentCache<String, Integer>(10, Duration.ZERO);
        cache.put("a", 1);
        assertThat(cache.get("a")).isEmpty();
    }
}
