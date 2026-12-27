package com.javaboard.dto.common;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class PageNavigationTest {

    @Test
    void middleOfTheLastNineteenPagesMatchesTheRequestedLayout() {
        // 이전 1 … 11 12 13 14 [15] 16 17 18 19 다음
        var nav = PageNavigation.of(15, 19);
        assertThat(nav.showFirst()).isTrue();
        assertThat(nav.leadingGap()).isTrue();
        assertThat(nav.pages()).containsExactly(11, 12, 13, 14, 15, 16, 17, 18, 19);
        assertThat(nav.trailingGap()).isFalse();
        assertThat(nav.showLast()).isFalse();
        assertThat(nav.hasPrevious()).isTrue();
        assertThat(nav.hasNext()).isTrue();
    }

    @Test
    void lastPageIsShownWithAGapWhenTheWindowDoesNotReachIt() {
        // 이전 1 … 11 12 13 14 [15] 16 17 18 19 … 30 다음
        var nav = PageNavigation.of(15, 30);
        assertThat(nav.pages()).containsExactly(11, 12, 13, 14, 15, 16, 17, 18, 19);
        assertThat(nav.showFirst()).isTrue();
        assertThat(nav.leadingGap()).isTrue();
        assertThat(nav.trailingGap()).isTrue();
        assertThat(nav.showLast()).isTrue();
    }

    @Test
    void windowStaysNinePagesWideNearTheEdges() {
        var first = PageNavigation.of(1, 30);
        assertThat(first.pages()).containsExactly(1, 2, 3, 4, 5, 6, 7, 8, 9);
        assertThat(first.showFirst()).isFalse();
        assertThat(first.hasPrevious()).isFalse();
        assertThat(first.showLast()).isTrue();

        var last = PageNavigation.of(30, 30);
        assertThat(last.pages()).containsExactly(22, 23, 24, 25, 26, 27, 28, 29, 30);
        assertThat(last.showFirst()).isTrue();
        assertThat(last.leadingGap()).isTrue();
        assertThat(last.showLast()).isFalse();
        assertThat(last.hasNext()).isFalse();
    }

    @Test
    void noGapIsShownWhenOnlyOnePageWouldBeSkipped() {
        // 1 2 3 4 5 [6] 7 8 9 10 … 30 — page 1 directly precedes the window, so no "…"
        var nav = PageNavigation.of(6, 30);
        assertThat(nav.pages()).containsExactly(2, 3, 4, 5, 6, 7, 8, 9, 10);
        assertThat(nav.showFirst()).isTrue();
        assertThat(nav.leadingGap()).isFalse();

        var nearEnd = PageNavigation.of(25, 30);
        assertThat(nearEnd.pages()).containsExactly(21, 22, 23, 24, 25, 26, 27, 28, 29);
        assertThat(nearEnd.trailingGap()).isFalse();
        assertThat(nearEnd.showLast()).isTrue();
    }

    @Test
    void fewPagesShowAllNumbersWithoutFirstOrLastLinks() {
        var nav = PageNavigation.of(2, 3);
        assertThat(nav.pages()).containsExactly(1, 2, 3);
        assertThat(nav.showFirst()).isFalse();
        assertThat(nav.showLast()).isFalse();
    }

    @Test
    void aPhoneShowsTheFivePagesAroundThisOne() {
        assertThat(near(15, 30)).containsExactly(13, 14, 15, 16, 17);
        // As many at either end, so that the links stand where they stood on the page before.
        assertThat(near(1, 30)).containsExactly(1, 2, 3, 4, 5);
        assertThat(near(2, 30)).containsExactly(1, 2, 3, 4, 5);
        assertThat(near(29, 30)).containsExactly(26, 27, 28, 29, 30);
        assertThat(near(30, 30)).containsExactly(26, 27, 28, 29, 30);
        assertThat(near(2, 3)).containsExactly(1, 2, 3);
        assertThat(near(1, 1)).containsExactly(1);
    }

    private static List<Integer> near(int current, int total) {
        var nav = PageNavigation.of(current, total);
        return nav.pages().stream().filter(nav::near).toList();
    }

    @Test
    void outOfRangeInputIsClamped() {
        var empty = PageNavigation.of(0, 0);
        assertThat(empty.current()).isEqualTo(1);
        assertThat(empty.total()).isEqualTo(1);
        assertThat(empty.pages()).containsExactly(1);
        assertThat(empty.hasPrevious()).isFalse();
        assertThat(empty.hasNext()).isFalse();

        assertThat(PageNavigation.of(99, 5).current()).isEqualTo(5);

        assertThat(PageNavigation.index(-3)).isZero();
        assertThat(PageNavigation.index(7)).isEqualTo(6);
        assertThat(PageNavigation.index(Integer.MAX_VALUE) * 1_000L).as("the rows before it").isLessThan(Integer.MAX_VALUE);
    }
}
