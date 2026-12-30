package com.javaboard.domain.answer;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/** A board that offers "AI 답 보기", and to whom (V197 {@code answer_boards}); it goes with its board. */
@Entity
@Table(name = "answer_boards", uniqueConstraints = @UniqueConstraint(name = "uk_answer_boards", columnNames = "board_id"))
public class AnswerBoard {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "board_id", nullable = false, updatable = false)
    private Long boardId;

    /** Never {@link ListAnswers#OFF}. */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private ListAnswers audience;

    protected AnswerBoard() {
    }

    public AnswerBoard(Long boardId, ListAnswers audience) {
        this.boardId = boardId;
        this.audience = audience;
    }

    public Long getBoardId() {
        return boardId;
    }

    public ListAnswers getAudience() {
        return audience;
    }

    public void offerTo(ListAnswers audience) {
        this.audience = audience;
    }
}
