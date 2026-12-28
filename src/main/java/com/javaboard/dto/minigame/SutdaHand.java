package com.javaboard.dto.minigame;

import java.util.List;
import java.util.Map;

/**
 * Two cards of 섯다 and what they are worth: 광땡, 땡, the six named pairs, then the last digit of the months added
 * (끗). A hand of a larger {@code strength} wins, equal ones draw. The hands that beat only certain others (땡잡이,
 * 암행어사) or call the round off (구사) are not played.
 */
public record SutdaHand(SutdaCard first, SutdaCard second, int strength, String name) implements java.io.Serializable {

    private static final List<String> PAIRS =
            List.of("일땡", "이땡", "삼땡", "사땡", "오땡", "육땡", "칠땡", "팔땡", "구땡", "장땡");
    /** The named pairs by their months (the smaller one times 100, and the other), the strongest first. */
    private static final List<Integer> NAMED = List.of(102, 104, 109, 110, 410, 406);
    private static final Map<Integer, String> NAMES =
            Map.of(102, "알리", 104, "독사", 109, "구삥", 110, "장삥", 410, "장사", 406, "세륙");

    public static SutdaHand of(SutdaCard first, SutdaCard second) {
        int low = Math.min(first.month(), second.month());
        int high = Math.max(first.month(), second.month());
        if (first.gwang() && second.gwang()) {
            return new SutdaHand(first, second, low == 3 ? 301 : 300, low + "" + high + "광땡");
        }
        if (low == high) {
            return new SutdaHand(first, second, 200 + low, PAIRS.get(low - 1));
        }
        int pair = low * 100 + high;
        if (NAMES.containsKey(pair)) {
            return new SutdaHand(first, second, 100 + NAMED.size() - NAMED.indexOf(pair), NAMES.get(pair));
        }
        int last = (low + high) % 10;
        return new SutdaHand(first, second, last, last == 9 ? "갑오" : last == 0 ? "망통" : last + "끗");
    }

    public List<SutdaCard> cards() {
        return List.of(first, second);
    }
}
