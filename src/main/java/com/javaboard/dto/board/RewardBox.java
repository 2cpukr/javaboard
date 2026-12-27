package com.javaboard.dto.board;

/**
 * What a post pays, in the small box at the right end of its title ({@code BoardSkin.rewardBox}, a Q&A question's
 * reward): {@code fragments/post :: reward}.
 *
 * @param words what the points are called (e.g. "채택 포인트"); only read out
 * @param done  drawn as finished (grey) rather than open (amber)
 */
public record RewardBox(String words, long points, boolean done) {
}
