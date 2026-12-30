package com.javaboard.dto.adcheck;

/**
 * What one AI made of a tried post.
 *
 * @param ai      its id
 * @param seconds how long it took, e.g. {@code 1.2}; {@code null} when it was not asked
 * @param title   the score and what would happen to the post, e.g. "92점, 신고 관리에 올림"
 * @param summary why it gives this score
 * @param failure why there is no answer; {@code null} when there is
 */
public record AdCheckTry(String ai, String seconds, String title, String summary, String failure) {
}
