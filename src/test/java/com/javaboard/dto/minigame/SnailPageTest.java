package com.javaboard.dto.minigame;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/** The snail picked at the start, and the points offered as buttons: the least, 1.5 times and twice it, within the most. */
class SnailPageTest {

    private static SnailPage page(int min, int max) {
        return new SnailPage(5, min, max, BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE, 20, true, 20);
    }

    private static List<Long> bets(int min, int max) {
        return page(min, max).bets();
    }

    @Test
    void anyOfTheSnailsMayBePickedAtTheStart() {
        assertThat(Stream.generate(page(200, 1000)::startingSnail).limit(500).distinct())
                .containsExactlyInAnyOrder(1, 2, 3, 4, 5);
    }

    @Test
    void theLeastOneAndAHalfTimesAndTwiceIt() {
        assertThat(bets(200, 1000)).containsExactly(200L, 300L, 400L);
        assertThat(bets(11, 100)).as("rounded up").containsExactly(11L, 17L, 22L);
        assertThat(bets(1, 100)).as("each once").containsExactly(1L, 2L);
    }

    @Test
    void noneIsOverTheMost() {
        assertThat(bets(100, 180)).containsExactly(100L, 150L, 180L);
        assertThat(bets(100, 120)).containsExactly(100L, 120L);
        assertThat(bets(1_000_000, 1_000_000)).containsExactly(1_000_000L);
    }
}
