package com.javaboard.service.board.skin;

/**
 * The notes beside "AI 답 보기" ({@link BoardSkin#answerNotes()}).
 *
 * @param about   what the AI does with the posts found
 * @param warning what to mind of its answer
 */
public record AnswerNotes(String about, String warning) {

    static final AnswerNotes ANY = new AnswerNotes("찾은 글을 AI가 읽고 짧게 답합니다.", "틀릴 수 있으니 아래 글을 확인하세요.");
}
