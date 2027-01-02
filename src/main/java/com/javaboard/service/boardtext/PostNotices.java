package com.javaboard.service.boardtext;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.PostNoticePosition;
import com.javaboard.dto.board.PostNotice;
import com.javaboard.service.editor.RenderContext;
import com.javaboard.service.editor.RichDocuments;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * A board's post notice as pages and the app show it: its words, and the HTML of one written in the web editor with only
 * what is allowed there now.
 */
@Component
public class PostNotices {

    private final RichDocuments documents;

    public PostNotices(RichDocuments documents) {
        this.documents = documents;
    }

    /** The board's notice, or {@code null} while it is not shown. */
    public PostNotice of(Board board) {
        var text = board.getPostNotice();
        if (board.getPostNoticePosition() == PostNoticePosition.NONE || text == null || text.isBlank()) {
            return null;
        }
        var html = board.getPostNoticeDoc() == null ? ""
                : documents.render(board.getPostNoticeDoc(), new RenderContext(Map.of()));
        return new PostNotice(board.getPostNoticePosition(), text, html.isEmpty() ? null : html);
    }
}
