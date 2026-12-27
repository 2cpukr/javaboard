package com.javaboard.dto.board;

import com.javaboard.domain.board.BoardCategory;
import com.javaboard.domain.board.ExtraColumn;

import java.util.List;

/**
 * The category as a field of the post form, drawn and sent like a board skin's own fields ({@code fragments/skin ::
 * fields}, {@code extras[category]}), so the app offers it too without knowing it: the category's name is the value.
 */
public record CategoryField(boolean required, List<String> choices) {

    /** The key in the form's {@code extras}; no skin field may use it (BoardSkins). */
    public static final String NAME = "category";
    public static final String LABEL = "카테고리";

    public String name() { return NAME; }
    public String label() { return LABEL; }
    public ExtraColumn.Kind kind() { return ExtraColumn.Kind.TEXT; }
    public int maxLength() { return BoardCategory.MAX_NAME; }
    public String prompt() { return "카테고리를 고르세요"; }
    public String formLabel() { return LABEL; }
    public String note() { return null; }
}
