package com.javaboard.dto.board;

import com.javaboard.domain.board.PostNoticePosition;
import com.javaboard.dto.common.LinkedText;

import java.util.List;

/**
 * A board's post notice (V45), shown on its posts where {@code top} and {@code bottom} say and always over the form they are
 * written in: its text in parts, web addresses ({@code http://}, {@code https://}) as links ({@code href} set) and the rest
 * as plain text. One written in the web editor (V223) has its HTML too, written by the site; an app without it shows the parts.
 */
public record PostNotice(boolean top, boolean bottom, List<LinkedText.Part> parts, String html) {

    public PostNotice(PostNoticePosition position, String text, String html) {
        this(position.top(), position.bottom(), LinkedText.of(text), html);
    }
}
