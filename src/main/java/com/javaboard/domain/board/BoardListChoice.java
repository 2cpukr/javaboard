package com.javaboard.domain.board;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/** The check buttons a member left on over a board's list (V196); no row when none is. */
@Entity
@Table(name = "board_list_choices", uniqueConstraints =
        @UniqueConstraint(name = "uk_board_list_choices_user_board", columnNames = {"user_id", "board_id"}))
public class BoardListChoice {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private Long userId;

    @Column(name = "board_id", nullable = false, updatable = false)
    private Long boardId;

    /** The key of a state of the board's skin ({@code PostState}). */
    @Column(name = "post_state", length = 20)
    private String state;

    @Column(name = "general_only", nullable = false)
    private Boolean general = false;

    protected BoardListChoice() {
    }

    public BoardListChoice(Long userId, Long boardId, String state, boolean general) {
        this.userId = userId;
        this.boardId = boardId;
        this.state = state;
        this.general = general;
    }

    public Long getId() { return id; }
    public Long getUserId() { return userId; }
    public Long getBoardId() { return boardId; }
    public String getState() { return state; }
    public boolean isGeneral() { return Boolean.TRUE.equals(general); }
}
