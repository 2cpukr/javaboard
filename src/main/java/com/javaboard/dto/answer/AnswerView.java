package com.javaboard.dto.answer;

import java.util.List;

/**
 * An AI's answer from the posts a search found.
 *
 * @param sentences plain text, each with the numbers of the posts it comes from ({@link Source#number})
 * @param scope     among which posts it looked, e.g. "판매중인 글에서 찾음"
 * @param sources   the posts it used
 * @param left      how many answers the member may still ask for today
 * @param problem   why there is no answer; {@code null} when there is
 */
public record AnswerView(List<Sentence> sentences, String scope, List<Source> sources, int left, String problem) {

    public record Sentence(String text, List<Integer> sources) {
    }

    public record Source(int number, String title, String author, String address) {
    }

    public static AnswerView none(String problem, int left) {
        return new AnswerView(List.of(), null, List.of(), left, problem);
    }
}
