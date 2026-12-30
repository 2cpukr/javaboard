package com.javaboard.dto.answer;

import java.util.List;

/**
 * What a try of "AI 답 보기" found and answered.
 *
 * @param sentences each with the numbers of the posts it comes from
 * @param problem   why there is no answer; {@code null} when there is
 */
public record AnswerTry(List<Found> found, List<AnswerView.Sentence> sentences, String problem) {

    /**
     * @param how      "낱말", "뜻" or both
     * @param nearness how near it is in meaning, e.g. {@code 0.71}; {@code null} when not found so
     */
    public record Found(int number, String title, String address, String how, String nearness) {
    }
}
