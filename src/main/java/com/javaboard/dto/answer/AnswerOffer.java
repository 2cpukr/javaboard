package com.javaboard.dto.answer;

/**
 * "AI 답 보기" over a searched list.
 *
 * @param about   what the AI does, before it is asked
 * @param warning what to mind of its answer
 * @param left    how many answers the member may still ask for today
 */
public record AnswerOffer(String about, String warning, int left) {
}
