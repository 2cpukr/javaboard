package com.javaboard.dto.minigame;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.LongStream;

/**
 * The snail race page: the rules from the settings, whether points are on, and for a signed-in member the rounds left
 * today ({@code left} is null for visitors).
 */
public record SnailPage(int snails, int minBet, int maxBet, BigDecimal firstTimes, BigDecimal secondTimes,
                        BigDecimal thirdTimes, int dailyPlays, boolean pointsOn, Integer left) {

    /** The snails' numbers, 1 first. */
    public List<Integer> numbers() {
        return java.util.stream.IntStream.rangeClosed(1, snails).boxed().toList();
    }

    /** The snail picked when the page opens, another one each time; the member may change it. */
    public int startingSnail() {
        return ThreadLocalRandom.current().nextInt(snails) + 1;
    }

    /**
     * The points to pick with one press: the least bet, 1.5 times it (rounded up) and twice it, none over the most
     * and each once. Also in the app's answer, so the web and the app offer the same.
     */
    @JsonProperty("bets")
    public List<Long> bets() {
        return LongStream.of(minBet, (minBet * 3L + 1) / 2, minBet * 2L).map(bet -> Math.min(bet, maxBet))
                .distinct().boxed().toList();
    }

    /** What each paying place gives, for the rules. */
    public List<SnailPay> pays() {
        return SnailPay.of(firstTimes, secondTimes, thirdTimes);
    }

    public boolean canPlay() {
        return pointsOn && left != null && left > 0;
    }
}
