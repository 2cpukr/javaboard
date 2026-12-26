package com.javaboard.dto.board;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.PostNoticePosition;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * A board's post notice (V45), shown on its posts where {@code top} and {@code bottom} say and always over the form they are
 * written in: its text in parts, web addresses ({@code http://}, {@code https://}) as links ({@code href} set) and the rest
 * as plain text.
 */
public record PostNotice(boolean top, boolean bottom, List<Part> parts) {

    private static final Pattern LINK = Pattern.compile("https?://[^\\s<>\"']+[^\\s<>\"'.,;:!?)\\]]");

    /** A piece of the text; {@code href} is the address of a link, {@code null} for plain text. */
    public record Part(String text, String href) {
    }

    /** The board's notice, or {@code null} while it is not shown. */
    public static PostNotice of(Board board) {
        var position = board.getPostNoticePosition();
        if (position == PostNoticePosition.NONE || board.getPostNotice() == null || board.getPostNotice().isBlank()) {
            return null;
        }
        return new PostNotice(position.top(), position.bottom(), parts(board.getPostNotice()));
    }

    static List<Part> parts(String text) {
        var parts = new ArrayList<Part>();
        var matcher = LINK.matcher(text);
        int from = 0;
        while (matcher.find()) {
            if (matcher.start() > from) {
                parts.add(new Part(text.substring(from, matcher.start()), null));
            }
            parts.add(new Part(matcher.group(), matcher.group()));
            from = matcher.end();
        }
        if (from < text.length()) {
            parts.add(new Part(text.substring(from), null));
        }
        return List.copyOf(parts);
    }
}
