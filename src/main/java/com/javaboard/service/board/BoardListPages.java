package com.javaboard.service.board;

import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.ArticleSummary;
import com.javaboard.domain.board.Board;
import com.javaboard.repository.board.ArticleRepository;
import com.javaboard.repository.board.ArticleSummaryRepository;
import com.javaboard.repository.board.ArticleTextMatch;
import com.javaboard.repository.common.MatchingIds;
import com.javaboard.service.wordfilter.WordFilter;
import com.javaboard.service.wordfilter.WordFilterList;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;

/**
 * The pages of a board's list. A plain list: a page of a board's plain list (notices left out, list order), with the kept post count ({@link BoardPostCounts})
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
    private final WordFilter wordFilter;

    BoardListPages(ArticleSummaryRepository summaries, ArticleRepository articles, BoardPostCounts counts,
                   WordFilter wordFilter) {
        this.summaries = summaries;
        this.articles = articles;
        this.counts = counts;
        this.wordFilter = wordFilter;
    }

    /**
     * A page of the posts matching {@code where} on the board (a search, or a list of one's own posts), counted.
     * A search leaves out posts with a search-hidden word (admin 금지어, {@link WordFilterList#SEARCH_HIDDEN}).
     */
    Page<ArticleSummary> matching(Board board, Specification<Article> where, boolean search, Pageable page) {
        if (search) {
            where = where.and(ArticleTextMatch.noneOf(wordFilter.words(WordFilterList.SEARCH_HIDDEN)));
        }
        Specification<ArticleSummary> onBoard = (root, query, cb) -> cb.equal(root.get("board"), board);
        return summaries.findAll(onBoard.and(MatchingIds.of(Article.class, where)), page);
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
