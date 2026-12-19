package com.javaboard.dto.minigame;

import java.util.List;

/**
 * One finished snail race: the snail bet on, the bet, every snail in finishing order (winner first), the bet snail's
 * place, what it paid back, the member's points after it and the rounds left today.
 */
public record SnailResult(int pick, long bet, List<Integer> order, int place, long payout, long balance, int left)
        implements java.io.Serializable {

    /** Points won (positive) or lost (negative) in this round. */
    public long net() {
        return payout - bet;
    }

    /** The order as "3,1,5,2,4" for the page's script. */
    public String orderText() {
        return String.join(",", order.stream().map(String::valueOf).toList());
    }
}
