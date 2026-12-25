package com.javaboard.service.post;

import com.javaboard.domain.board.Board;
import com.javaboard.dto.board.ArticleView;
import com.javaboard.dto.board.BoardPermissions;
import com.javaboard.service.board.ArticleReading;
import com.javaboard.service.board.ArticleViewQuery;
import com.javaboard.service.board.ArticleViews;
import com.javaboard.service.board.ClosedPostException;
import com.javaboard.service.board.OpeningCharge;
import org.springframework.stereotype.Component;

import java.util.List;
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
    private final List<OpeningCharge> charges;

    public PostReader(ArticleReading reading, ArticleViews views, ArticleViewQuery articles, List<OpeningCharge> charges) {
        this.charges = charges;
        this.reading = reading;
        this.views = views;
        this.articles = articles;
    }

    /**
     * Opens the post; {@code readerKey} tells readers apart for the view count (none: not counted). Throws
     * {@link ClosedPostException} for a post closed to this viewer, whose page is {@link #closed}.
     */
    public Opened open(Board board, Long id, Long viewerId, BoardPermissions permissions,
                       Optional<String> readerKey) {
        var opened = reading.openPage(board, id, viewerId, permissions);
        readerKey.ifPresent(reader -> views.count(reader, opened.head(), viewerId));
        return new Opened(opened, articles.view(board, opened, viewerId, permissions));
    }

    /**
     * Whether a browser may fetch the board's posts before its reader clicked (the page is then opened without a
     * reader key and reported by {@link #seen} once shown): not where opening a post takes or gives points.
     */
    public boolean fetchableAhead(Board board) {
        return charges.stream().noneMatch(charge -> charge.chargesOn(board.getId()));
    }

    /** Refuses (403, 404) a post this viewer may not read, like opening it does, without opening it. */
    public void requireReadable(Board board, Long id, Long viewerId, BoardPermissions permissions) {
        reading.checkHead(board, id, viewerId, permissions);
    }

    /** Counts the view of a post whose page was fetched ahead and is now shown to its reader. */
    public void seen(Board board, Long id, Long viewerId, BoardPermissions permissions, String readerKey) {
        if (fetchableAhead(board)) {
            views.count(readerKey, reading.checkHead(board, id, viewerId, permissions), viewerId);
        }
    }

    /** A post closed to this viewer: shown for its title and the notice only. */
    public ArticleView closed(Board board, Long id, Long viewerId, BoardPermissions permissions) {
        return articles.view(board, id, viewerId, permissions);
    }
}
