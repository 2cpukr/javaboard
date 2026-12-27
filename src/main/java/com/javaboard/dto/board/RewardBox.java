package com.javaboard.dto.board;

/**
 * What a post pays, in the small box at the right end of its title ({@code BoardSkin.rewardBox}, a Q&A question's
 * reward): {@code fragments/post :: reward}.
 *
 * @param words before the points (e.g. "채택되면"); only read out when {@code done}
 * @param note  shown on pointing at the box, or {@code null} for none
 * @param done  drawn as finished (grey) rather than open (amber)
 */
public record RewardBox(String words, long points, String note, boolean done) {
}
