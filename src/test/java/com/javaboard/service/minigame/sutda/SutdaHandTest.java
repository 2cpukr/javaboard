package com.javaboard.service.minigame.sutda;

import com.javaboard.dto.minigame.SutdaCard;
import com.javaboard.dto.minigame.SutdaHand;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

/** The hands of 섯다 in order, the dealing, and what the win's multiple means for a member who always chooses well. */
class SutdaHandTest {

    private static SutdaHand hand(int first, int second) {
        return SutdaHand.of(new SutdaCard(first), new SutdaCard(second));
    }

    /** The month's first card is 0, its second 1. */
    private static int card(int month, int second) {
        return (month - 1) * 2 + second;
    }

    @Test
    void theHandsAreNamedAndOrdered() {
        var fromTheBest = List.of(hand(card(8, 0), card(3, 0)), hand(card(1, 0), card(3, 0)),
                hand(card(10, 0), card(10, 1)), hand(card(9, 0), card(9, 1)), hand(card(1, 0), card(1, 1)),
                hand(card(2, 0), card(1, 1)), hand(card(1, 0), card(4, 0)), hand(card(9, 0), card(1, 0)),
                hand(card(1, 0), card(10, 0)), hand(card(4, 0), card(10, 0)), hand(card(6, 0), card(4, 0)),
                hand(card(3, 0), card(6, 0)), hand(card(3, 0), card(5, 0)), hand(card(5, 0), card(6, 0)),
                hand(card(2, 0), card(8, 0)));
        assertThat(fromTheBest).extracting(SutdaHand::name).containsExactly("38광땡", "13광땡", "장땡", "구땡", "일땡",
                "알리", "독사", "구삥", "장삥", "장사", "세륙", "갑오", "8끗", "1끗", "망통");
        assertThat(fromTheBest).extracting(SutdaHand::strength).isSortedAccordingTo(java.util.Comparator.reverseOrder())
                .doesNotHaveDuplicates();
        assertThat(hand(card(1, 0), card(8, 0)).strength()).as("18 and 13 draw").isEqualTo(fromTheBest.get(1).strength());
        assertThat(hand(card(3, 1), card(8, 0)).name()).as("only the 광 cards make 광땡").isEqualTo("1끗");
        assertThat(new SutdaCard(card(3, 0)).label()).isEqualTo("3월 광");
        assertThat(new SutdaCard(card(10, 1)).label()).isEqualTo("10월");
    }

    @Test
    void fourDifferentCardsAreDealtAndEveryCardComesUp() {
        var deck = new SutdaDeck();
        var seen = new HashSet<Integer>();
        for (int i = 0; i < 500; i++) {
            var cards = deck.deal();
            assertThat(cards).hasSize(4).doesNotHaveDuplicates().allMatch(card -> card >= 0 && card < SutdaCard.COUNT);
            seen.addAll(cards);
        }
        assertThat(seen).hasSize(SutdaCard.COUNT);
    }

    /**
     * Over every deal: a member who goes only when that loses less than folding must not gain points at the default
     * multiple (they would grow without end), and from 1.9 would, as the setting's description says.
     */
    @Test
    void theDefaultMultipleDoesNotMakePointsGrow() {
        assertThat(gainOfTheBestPlay(Double.parseDouble(SutdaSettings.DEFAULT_TIMES))).isBetween(-6.0, -4.0);
        assertThat(gainOfTheBestPlay(1.9)).isPositive();
    }

    /** Points gained a round on average with a first bet of 100. */
    private static double gainOfTheBestPlay(double times) {
        double total = 0;
        int hands = 0;
        for (int a = 0; a < SutdaCard.COUNT; a++) {
            for (int b = a + 1; b < SutdaCard.COUNT; b++) {
                int first = a;
                int second = b;
                int mine = hand(a, b).strength();
                var left = IntStream.range(0, SutdaCard.COUNT).filter(card -> card != first && card != second).toArray();
                double back = 0;
                int deals = 0;
                for (int c = 0; c < left.length; c++) {
                    for (int d = c + 1; d < left.length; d++) {
                        int computers = hand(left[c], left[d]).strength();
                        back += mine > computers ? 200 * times : mine == computers ? 200 : 0;
                        deals++;
                    }
                }
                total += Math.max(-100, back / deals - 200);
                hands++;
            }
        }
        return total / hands;
    }
}
