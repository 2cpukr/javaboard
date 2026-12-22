package com.javaboard.dto.board;

import com.javaboard.domain.board.BoardCategory;
import io.swagger.v3.oas.annotations.media.Schema;

/** A category of a board's posts, as lists and the board dialog show it. */
@Schema(description = "게시판 카테고리")
public record CategoryView(Long id, String name) {

    public static CategoryView of(BoardCategory category) {
        return new CategoryView(category.getId(), category.getName());
    }
}
