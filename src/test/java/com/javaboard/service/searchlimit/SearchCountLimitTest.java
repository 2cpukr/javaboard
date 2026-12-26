package com.javaboard.service.searchlimit;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** "더 찾기" counts on to twice as many until the most results a search may show, and never past it. */
class SearchCountLimitTest {

    private static final int MAX = 2_500;

    /** The limits counted to while the visitor keeps asking for the page after the last one. */
    private static List<Integer> asked(int first, int matches) {
        var limits = new ArrayList<Integer>();
        for (int limit = first; ; ) {
            limits.add(limit);
            int matching = Math.min(matches, limit);
            int pages = SearchCountLimit.pages(matching, 20, MAX);
            int next = SearchCountLimit.enough(limit, matches > limit, pages + 1, pages, matching, MAX);
            if (next == limit) {
                return limits;
            }
            limit = next;
        }
    }

    @Test
    void countingGoesOnToTheMostASearchShows() {
        assertThat(asked(500, 100_000)).containsExactly(500, 1_000, 2_000, 2_500);
        assertThat(asked(500, 700)).containsExactly(500, 1_000);
        assertThat(asked(500, 30)).containsExactly(500);
        assertThat(asked(5_000, 100_000)).as("a first count past the most is not raised").containsExactly(5_000);
        assertThat(SearchCountLimit.enough(500, true, 25, 25, 500, MAX)).as("the page is there").isEqualTo(500);
    }

    @Test
    void noPageComesAfterTheMostASearchShows() {
        assertThat(SearchCountLimit.pages(2_500, 20, MAX)).isEqualTo(125);
        assertThat(SearchCountLimit.pages(9_999, 20, MAX)).isEqualTo(125);
        assertThat(SearchCountLimit.pages(2_481, 30, MAX)).isEqualTo(83);
        assertThat(SearchCountLimit.pages(0, 20, MAX)).isZero();
    }

    @Test
    void aSearchStopsOnlyWhenThereAreMoreResults() {
        assertThat(SearchCountLimit.stoppedAt(2_500, true, MAX)).isEqualTo(2_500);
        assertThat(SearchCountLimit.stoppedAt(2_501, false, MAX)).isEqualTo(2_500);
        assertThat(SearchCountLimit.stoppedAt(2_500, false, MAX)).as("all of them can be seen").isZero();
        assertThat(SearchCountLimit.stoppedAt(500, true, MAX)).as("더 찾기 goes on").isZero();
    }
}
