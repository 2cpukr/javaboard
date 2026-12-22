package com.javaboard.domain.board;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** A category of a board's posts (V119), in the order administrators put them. Deleting one leaves its posts without. */
@Entity
@Table(name = "board_categories")
public class BoardCategory {

    public static final int MAX_NAME = 30;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "board_id", nullable = false, updatable = false)
    private Long boardId;

    @Column(nullable = false, length = MAX_NAME)
    private String name;

    @Column(name = "sort_order", nullable = false)
    private Integer sortOrder = 0;

    protected BoardCategory() {
    }

    public BoardCategory(Long boardId, String name, int sortOrder) {
        this.boardId = boardId;
        change(name, sortOrder);
    }

    public final void change(String name, int sortOrder) {
        this.name = name;
        this.sortOrder = sortOrder;
    }

    public Long getId() { return id; }
    public Long getBoardId() { return boardId; }
    public String getName() { return name; }
}
