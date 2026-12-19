package com.javaboard.domain.giveaway;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

/** Every lane of a drawn ladder ends at a different result; rungs never touch; the stored text reads back. */
class LadderTest {

    @Test
    void everyLaneEndsAtADifferentResult() {
        var random = new Random(3);
        for (int count = 2; count <= 10; count++) {
            final int lanes = count;
            for (int i = 0; i < 50; i++) {
                var ladder = Ladder.draw(lanes, random);
                var ends = IntStream.range(0, lanes).map(ladder::follow).boxed().toList();
                assertThat(new HashSet<>(ends)).hasSize(lanes).allMatch(end -> end >= 0 && end < lanes);
                for (var rung : ladder.rungs()) {
                    assertThat(ladder.rungs()).doesNotContain(new Ladder.Rung(rung.row(), rung.lane() + 1));
                }
            }
        }
    }

    @Test
    void aRungSwapsItsTwoLanes() {
        var ladder = new Ladder(3, List.of(new Ladder.Rung(0, 0), new Ladder.Rung(1, 1)));
        assertThat(IntStream.range(0, 3).map(ladder::follow).boxed().toList()).containsExactly(2, 0, 1);
        assertThat(Ladder.parse(3, ladder.text())).isEqualTo(ladder);
        assertThat(ladder.text()).isEqualTo("0:0;1:1");
    }
}
