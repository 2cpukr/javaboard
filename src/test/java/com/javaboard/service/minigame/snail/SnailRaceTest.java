package com.javaboard.service.minigame.snail;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** The drawn finishing order holds every snail once; the payout follows the place. */
class SnailRaceTest {

    private final SnailSettings settings = mock(SnailSettings.class);
    private final SnailRace race = new SnailRace(settings, new Random(7));

    @Test
    void everySnailFinishesOnce() {
        var order = race.run(5);
        assertThat(order).hasSize(5).containsExactlyInAnyOrder(1, 2, 3, 4, 5);
    }

    @Test
    void everySnailCanWin() {
        var winners = new java.util.HashSet<Integer>();
        for (int i = 0; i < 200; i++) {
            winners.add(race.run(4).getFirst());
        }
        assertThat(winners).containsExactlyInAnyOrder(1, 2, 3, 4);
    }

    @Test
    void theFirstThreePayTimesTheBetWithoutPartsOfAPoint() {
        when(settings.firstTimes()).thenReturn(new BigDecimal("2.5"));
        when(settings.secondTimes()).thenReturn(new BigDecimal("1.1"));
        when(settings.thirdTimes()).thenReturn(new BigDecimal("0.5"));
        assertThat(race.payout(1, 100)).isEqualTo(250);
        assertThat(race.payout(2, 100)).isEqualTo(110);
        assertThat(race.payout(3, 100)).isEqualTo(50);
        assertThat(race.payout(4, 100)).isZero();
        assertThat(race.payout(1, 15)).as("37.5").isEqualTo(37);
        assertThat(race.payout(3, 1)).as("0.5").isZero();
    }
}
