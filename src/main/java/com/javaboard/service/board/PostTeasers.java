package com.javaboard.service.board;

import com.javaboard.domain.board.ArticleSummary;
import com.javaboard.domain.board.Board;
import com.javaboard.repository.board.ArticleRepository;
import com.javaboard.repository.board.ArticleSummaryRepository;
import com.javaboard.service.board.share.PostShares;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Chosen posts of one board for another module's list: their summaries, and the start of their text and their picture
 * for those whose text the viewer may see ({@link ArticleReading#showsText}). One query each, never the whole text.
 */
@Component
public class PostTeasers {

    /** The start of a post's text on one line, and its picture's address ({@code null} for none). */
    public record Teaser(String opening, String imageUrl) {
    }

    private final ArticleSummaryRepository summaries;
    private final ArticleRepository articles;
    private final ArticleThumbnails thumbnails;

    public PostTeasers(ArticleSummaryRepository summaries, ArticleRepository articles, ArticleThumbnails thumbnails) {
        this.summaries = summaries;
        this.articles = articles;
        this.thumbnails = thumbnails;
    }

    @Transactional(readOnly = true)
    public List<ArticleSummary> heads(Long boardId, Collection<Long> articleIds) {
        return articleIds.isEmpty() ? List.of() : summaries.findOnBoard(boardId, articleIds);
    }

    /** Each post's picture, for those that have one. */
    public Map<Long, String> pictures(Board board, Collection<Long> articleIds) {
        return thumbnails.of(board, articleIds);
    }

    @Transactional(readOnly = true)
    public Map<Long, Teaser> of(Board board, Collection<Long> articleIds) {
        var teasers = new HashMap<Long, Teaser>();
        if (!articleIds.isEmpty()) {
            var pictures = thumbnails.of(board, articleIds);
            for (var row : articles.findOpenings(board.getId(), articleIds)) {
                teasers.put(row.id(), new Teaser(PostShares.excerpt(row.opening()), pictures.get(row.id())));
            }
        }
        return teasers;
    }
}
