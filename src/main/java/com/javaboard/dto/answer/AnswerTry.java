package com.javaboard.dto.answer;

import com.javaboard.dto.ai.AiTryModel;

import java.util.List;

/**
 * What a try of "AI 답 보기" found and answered.
 *
 * @param answers one of each model asked
 * @param problem why none was asked; {@code null} when some were
 */
public record AnswerTry(List<Found> found, List<Answer> answers, String problem) {

    /**
     * @param sentences each with the numbers of the posts it comes from
     * @param problem   why there is no answer; {@code null} when there is
     */
    public record Answer(AiTryModel by, List<AnswerView.Sentence> sentences, String problem) {
    }

    /**
     * @param how      "낱말", "뜻" or both
     * @param nearness how near it is in meaning, e.g. {@code 0.71}; {@code null} when not found so
     */
    public record Found(int number, String title, String address, String how, String nearness) {
    }
}
