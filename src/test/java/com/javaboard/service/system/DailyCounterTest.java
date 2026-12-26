package com.javaboard.service.system;

import com.javaboard.config.StorageTimeZone;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Counting a visitor once a day per item and kind ({@link DailyCounter#countOnce}). */
class DailyCounterTest {

    private final List<String> written = new ArrayList<>();
    private final DailyCounter<Long> counts = new DailyCounter<>("test", 2, (id, day, counted) -> {
        written.add(id + ":" + counted[0] + "," + counted[1]);
        return true;
    }, new StorageTimeZone("Asia/Seoul"), () -> 60, false);

    @Test
    void aVisitorCountsOnceForEachItemAndKind() {
        for (int i = 0; i < 50; i++) {
            assertThat(counts.countOnce(1L, 0, "a")).isEqualTo(i == 0);
        }
        assertThat(counts.countOnce(1L, 1, "a")).as("another kind").isTrue();
        assertThat(counts.countOnce(2L, 0, "a")).as("another item").isTrue();
        assertThat(counts.countOnce(1L, 0, "b")).as("another visitor").isTrue();
        assertThat(counts.pending(1L, 0)).isEqualTo(2);
        counts.flush();
        assertThat(written).containsExactlyInAnyOrder("1:2,1", "2:1,0");
        assertThat(counts.countOnce(1L, 0, "a")).as("still once after the counts were written").isFalse();
    }

    @Test
    void theSameVisitorInParallelCountsOnce() throws Exception {
        try (var pool = java.util.concurrent.Executors.newFixedThreadPool(8)) {
            for (int i = 0; i < 1_000; i++) {
                int visitor = i % 10;
                pool.submit(() -> counts.countOnce(3L, 0, "v" + visitor));
            }
        }
        assertThat(counts.pending(3L, 0)).isEqualTo(10);
    }
}
