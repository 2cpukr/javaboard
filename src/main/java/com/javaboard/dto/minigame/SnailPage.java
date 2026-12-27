package com.javaboard.dto.minigame;

import java.math.BigDecimal;
import java.util.List;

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

    /** What each paying place gives, for the rules. */
    public List<SnailPay> pays() {
        return SnailPay.of(firstTimes, secondTimes, thirdTimes);
    }

    public boolean canPlay() {
        return pointsOn && left != null && left > 0;
    }
}
