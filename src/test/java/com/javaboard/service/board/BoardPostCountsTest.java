package com.javaboard.service.board;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/** A board's post count is counted once and kept until a post of that board changes. */
class BoardPostCountsTest {

    private final BoardPostCounts counts = new BoardPostCounts(Duration.ofMinutes(1));
    private final AtomicInteger counted = new AtomicInteger();

    private long count(long boardId, long total) {
        return counts.of(boardId, () -> {
            counted.incrementAndGet();
            return total;
        });
    }

    @Test
    void keepsTheCountUntilAPostOfTheBoardChanges() {
        assertThat(count(1L, 10)).isEqualTo(10);
        assertThat(count(1L, 11)).isEqualTo(10);
        assertThat(counted).hasValue(1);

        counts.onArticleDeleting(new ArticleDeletingEvent(2L, 5L, null, false));
        assertThat(count(1L, 11)).isEqualTo(10);

        counts.onArticleDeleting(new ArticleDeletingEvent(1L, 5L, null, false));
        assertThat(count(1L, 9)).isEqualTo(9);

        counts.onArticleFlagsChanged(new ArticleFlagsChangedEvent(1L, 5L));
        assertThat(count(1L, 8)).isEqualTo(8);
        assertThat(counted).hasValue(3);
    }
}
