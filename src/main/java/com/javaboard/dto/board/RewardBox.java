package com.javaboard.dto.board;

/**
 * What a post pays, in the small box at the right end of its title ({@code BoardSkin.rewardBox}, a Q&A question's
 * reward): {@code fragments/post :: reward}.
 *
 * @param name  what the points are called (e.g. "채택 포인트"); only read out
 * @param words before the points while open (e.g. "채택 되면"), or {@code null} for the points alone
 * @param note  after the points (e.g. "2027-12-28까지"), or {@code null}
 * @param done  drawn as finished (grey) rather than open (amber)
 */
public record RewardBox(String name, String words, long points, String note, boolean done) {
}
