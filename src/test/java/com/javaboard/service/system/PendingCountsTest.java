package com.javaboard.service.system;

import com.javaboard.service.system.PendingCounts.AfterFailure;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

/** Counts kept in memory are written in batches, and what could not be written is written the next time. */
class PendingCountsTest {

    private final QueueActivity activity = new QueueActivity();
    private final List<Map<String, String>> written = new ArrayList<>();
    private final AtomicBoolean failing = new AtomicBoolean();

    private PendingCounts<String, String> counts(int batchSize, AfterFailure afterFailure) {
        return new PendingCounts<>("tests", batchSize, afterFailure, (earlier, later) -> earlier + later, activity, batch -> {
            if (failing.getAndSet(false)) {
                throw new IllegalStateException("database away");
            }
            written.add(Map.copyOf(batch));
            return batch.size();
        });
    }

    @Test
    void addsUpByKeyAndWritesOnce() {
        var counts = counts(10, AfterFailure.STOP);
        counts.add("a", "1");
        counts.add("a", "2");
        counts.add("b", "3");

        counts.flush();
        counts.flush();

        assertThat(written).containsExactly(Map.of("a", "12", "b", "3"));
        assertThat(counts.size()).isZero();
        assertThat(activity.status("x", 0).written()).isEqualTo(2);
    }

    @Test
    void aFailureStopsTheRestOrOnlyItsOwnBatch() {
        for (var afterFailure : AfterFailure.values()) {
            written.clear();
            var counts = counts(1, afterFailure);
            List.of("a", "b", "c").forEach(key -> counts.add(key, "1"));
            failing.set(true);

            counts.flush();

            assertThat(written).hasSize(afterFailure == AfterFailure.STOP ? 0 : 2);
            assertThat(counts.size()).isEqualTo(afterFailure == AfterFailure.STOP ? 3 : 1);
            counts.flush();
            assertThat(written).hasSize(3);
            assertThat(counts.size()).isZero();
        }
        assertThat(activity.status("x", 0).lastError()).contains("database away");
    }

    @Test
    void whatWasCountedDuringAFailedWriteComesAfterIt() {
        var self = new AtomicReference<PendingCounts<String, String>>();
        var counts = new PendingCounts<String, String>("tests", 10, AfterFailure.STOP, (earlier, later) -> earlier + later,
                activity, batch -> {
            self.get().add("a", "later");
            throw new IllegalStateException("database away");
        });
        self.set(counts);
        counts.add("a", "earlier-");

        counts.flush();

        assertThat(counts.waiting()).containsExactly(Map.entry("a", "earlier-later"));
    }

    @Test
    void hasRoomForAKnownKeyWhenFull() {
        var counts = counts(1, AfterFailure.STOP);
        counts.add("a", "1");

        assertThat(counts.hasRoom("a", 1)).isTrue();
        assertThat(counts.hasRoom("b", 1)).isFalse();
        assertThat(counts.hasRoom("b", 2)).isTrue();
    }
}
