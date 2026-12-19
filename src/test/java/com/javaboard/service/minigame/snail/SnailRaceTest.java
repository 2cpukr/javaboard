package com.javaboard.service.minigame.snail;

import org.junit.jupiter.api.Test;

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
    void firstAndSecondPayTimesTheBetThirdTheConsolation() {
        when(settings.firstTimes()).thenReturn(3);
        when(settings.secondTimes()).thenReturn(1);
        when(settings.thirdPoints()).thenReturn(50);
        assertThat(race.payout(1, 200)).isEqualTo(600);
        assertThat(race.payout(2, 200)).isEqualTo(200);
        assertThat(race.payout(3, 200)).isEqualTo(50);
        assertThat(race.payout(4, 200)).isZero();
    }
}
