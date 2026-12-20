package com.javaboard.service.post;

import com.javaboard.domain.board.Board;
import com.javaboard.dto.board.ArticleView;
import com.javaboard.dto.board.BoardPermissions;
import com.javaboard.service.board.ArticleReading;
import com.javaboard.service.board.ArticleViewQuery;
import com.javaboard.service.board.ArticleViews;
import com.javaboard.service.board.ClosedPostException;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * Opening a post for its page, the same on the web ({@code BoardReadController}) and in the app
 * ({@code AppArticleViewer}): the reading rules ({@link ArticleReading}: permission, secret posts, points, closed
 * posts), one view counted for the reader, and the post as shown ({@link ArticleViewQuery}).
 */
@Component
public class PostReader {

    /** The opened post (its whole text read only when asked for) and the post as shown. */
    public record Opened(ArticleReading.OpenedPost post, ArticleView article) {
    }

    private final ArticleReading reading;
    private final ArticleViews views;
    private final ArticleViewQuery articles;

    public PostReader(ArticleReading reading, ArticleViews views, ArticleViewQuery articles) {
        this.reading = reading;
        this.views = views;
        this.articles = articles;
    }

    /**
     * Opens the post; {@code readerKey} tells readers apart for the view count (none: not counted). Throws
     * {@link ClosedPostException} for a post closed to this viewer, whose page is {@link #closed}.
     */
    public Opened open(Board board, Long id, Long viewerId, boolean staff, BoardPermissions permissions,
                       Optional<String> readerKey) {
        var opened = reading.openPage(board, id, viewerId, staff, permissions);
        readerKey.ifPresent(reader -> views.count(reader, opened.head(), viewerId));
        return new Opened(opened, articles.view(board, opened, viewerId, permissions));
    }

    /** A post closed to this viewer: shown for its title and the notice only. */
    public ArticleView closed(Board board, Long id, Long viewerId, BoardPermissions permissions) {
        return articles.view(board, id, viewerId, permissions);
    }
}
