package com.javaboard.dto.minigame;

import java.util.List;

/**
 * The snail race page: the rules from the settings, whether points are on, and for a signed-in member the rounds left
 * today ({@code left} is null for visitors).
 */
public record SnailPage(int snails, int minBet, int maxBet, int firstTimes, int secondTimes, int thirdPoints,
                        int dailyPlays, boolean pointsOn, Integer left) {

    /** The snails' numbers, 1 first. */
    public List<Integer> numbers() {
        return java.util.stream.IntStream.rangeClosed(1, snails).boxed().toList();
    }

    public boolean canPlay() {
        return pointsOn && left != null && left > 0;
    }
}
