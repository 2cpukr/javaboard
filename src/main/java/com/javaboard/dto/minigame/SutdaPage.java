package com.javaboard.dto.minigame;

import java.math.BigDecimal;

/**
 * The 섯다 page: the rules from the settings, whether points are on, for a signed-in member the rounds left today
 * ({@code left} is null for visitors), and the round they have cards for: which it is ({@code round}, sent back with
 * their choice), its bet and their own hand ({@code round} and {@code hand} are null without one). The computer's cards are never here.
 */
public record SutdaPage(int minBet, int maxBet, BigDecimal winTimes, int dailyPlays, boolean pointsOn, Integer left,
                        String round, long bet, SutdaHand hand) {

    /** The member has cards and is to go or fold. */
    public boolean waiting() {
        return pointsOn && hand != null;
    }

    public boolean canPlay() {
        return pointsOn && hand == null && left != null && left > 0;
    }
}
