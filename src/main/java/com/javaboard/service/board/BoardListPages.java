package com.javaboard.service.board;

import com.javaboard.domain.board.ArticleSummary;
import com.javaboard.domain.board.Board;
import com.javaboard.repository.board.ArticleRepository;
import com.javaboard.repository.board.ArticleSummaryRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;

/**
 * A page of a board's plain list (notices left out, list order), with the kept post count ({@link BoardPostCounts})
 * instead of counting the board each time. Near the front it is one query. Deeper in (from
 * {@link #DEEP_OFFSET} posts skipped) the page's ids come first from the index alone ({@code idx_articles_plain_list})
 * and then its posts by id, so skipping thousands of posts reads index entries only, not the posts themselves
 * (a "deferred join"; plain SQL, no dialect).
 */
@Component
class BoardListPages {

    /** From how many skipped posts the ids are read first (page 11 of a 20-row board). */
    static final int DEEP_OFFSET = 200;

    private final ArticleSummaryRepository summaries;
    private final ArticleRepository articles;
    private final BoardPostCounts counts;

    BoardListPages(ArticleSummaryRepository summaries, ArticleRepository articles, BoardPostCounts counts) {
        this.summaries = summaries;
        this.articles = articles;
        this.counts = counts;
    }

    Page<ArticleSummary> page(Board board, Pageable page) {
        var found = posts(board, page);
        if (found.isEmpty() && page.getPageNumber() > 0) {
            counts.forget(board.getId()); // past the end: the kept count may be too high
        }
        long total = counts.of(board.getId(), () -> articles.countByBoardAndNoticeFalse(board));
        return new PageImpl<>(found, page, total);
    }

    private List<ArticleSummary> posts(Board board, Pageable page) {
        if (page.getOffset() < DEEP_OFFSET) {
            return summaries.findByBoardAndNoticeFalse(board, page);
        }
        var ids = summaries.findPlainListIds(board, PageRequest.of(page.getPageNumber(), page.getPageSize()));
        if (ids.isEmpty()) {
            return List.of();
        }
        var order = new HashMap<Long, Integer>();
        for (int i = 0; i < ids.size(); i++) {
            order.put(ids.get(i), i);
        }
        return summaries.findByIds(ids).stream().sorted(Comparator.comparing(article -> order.get(article.getId()))).toList();
    }
}
