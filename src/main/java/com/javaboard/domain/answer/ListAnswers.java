package com.javaboard.domain.answer;

/** To whom a board's searched list offers "AI 답 보기" ({@code answer_boards}, V197: a board without a row is OFF). */
public enum ListAnswers {
    /** Nobody (the default). */
    OFF("쓰지 않음"),
    /** Administrators signed in on the member side, to try it out. */
    ADMINS("관리자만 (시험)"),
    /** Every signed-in member. */
    MEMBERS("모든 회원");

    private final String label;

    ListAnswers(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
