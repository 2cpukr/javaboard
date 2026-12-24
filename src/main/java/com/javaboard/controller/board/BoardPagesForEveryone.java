package com.javaboard.controller.board;

import com.javaboard.exception.BusinessException;
import com.javaboard.security.PagesForEveryone;
import com.javaboard.service.board.ArticleReading;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.post.PostLister;
import org.springframework.stereotype.Component;

import java.util.regex.Pattern;

/**
 * The board pages everyone sees ({@link BoardReadController}'s): the list of a board visitors may list, and a post that
 * opens for them. The post is opened as a visitor would open it, so every rule of its page counts (a board for members or
 * for a level, a secret or closed post, one's own question, points for reading), and nothing changes by it: only a member
 * pays, and views are counted on the page.
 */
@Component
class BoardPagesForEveryone implements PagesForEveryone {

    /** {@code /boards/{code}} or {@code /boards/{code}/{id}}. */
    private static final Pattern PAGE = Pattern.compile("/boards/([^/]+)(?:/(\\d{1,18}))?");

    private final BoardAccess access;
    private final ArticleReading reading;

    BoardPagesForEveryone(BoardAccess access, ArticleReading reading) {
        this.access = access;
        this.reading = reading;
    }

    @Override
    public boolean shows(String path) {
        var page = PAGE.matcher(path);
        if (!page.matches()) {
            return false;
        }
        try {
            var board = access.open(page.group(1));
            var permissions = access.permissions(null, board);
            if (page.group(2) == null) {
                return permissions.list() && !PostLister.signInFirst(board, null);
            }
            reading.openHead(board, Long.valueOf(page.group(2)), null, permissions);
            return true;
        } catch (BusinessException refused) {
            return false;
        }
    }
}
