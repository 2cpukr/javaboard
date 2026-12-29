package com.javaboard.dto.board;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.PostNoticePosition;
import com.javaboard.dto.common.LinkedText;

import java.util.List;

/**
 * A board's post notice (V45), shown on its posts where {@code top} and {@code bottom} say and always over the form they are
 * written in: its text in parts, web addresses ({@code http://}, {@code https://}) as links ({@code href} set) and the rest
 * as plain text.
 */
public record PostNotice(boolean top, boolean bottom, List<LinkedText.Part> parts) {

    /** The board's notice, or {@code null} while it is not shown. */
    public static PostNotice of(Board board) {
        var position = board.getPostNoticePosition();
        if (position == PostNoticePosition.NONE || board.getPostNotice() == null || board.getPostNotice().isBlank()) {
            return null;
        }
        return new PostNotice(position.top(), position.bottom(), LinkedText.of(board.getPostNotice()));
    }
}
