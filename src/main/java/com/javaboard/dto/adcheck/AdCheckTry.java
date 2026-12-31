package com.javaboard.dto.adcheck;

import com.javaboard.dto.ai.AiTryModel;

/**
 * What one model made of a tried post.
 *
 * @param title   the score and what would happen to the post, e.g. "92점, 신고 관리에 올림"
 * @param summary why it gives this score
 * @param failure why there is no answer; {@code null} when there is
 */
public record AdCheckTry(AiTryModel by, String title, String summary, String failure) {
}
