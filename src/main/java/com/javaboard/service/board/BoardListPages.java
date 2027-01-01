package com.javaboard.service.board;

import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.ArticleSummary;
import com.javaboard.domain.board.Board;
import com.javaboard.dto.board.ArticleSearch;
import com.javaboard.repository.board.ArticleRepository;
import com.javaboard.repository.board.ArticleSummaryRepository;
import com.javaboard.repository.common.MatchingIds;
import org.springframework.beans.factory.ObjectProvider;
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
 * The pages of a board's list. A plain list: a page of a board's plain list (list order, a notice in its place like any post), with the kept post count ({@link BoardPostCounts})
 * instead of counting the board each time. Near the front it is one query. Deeper in (from
 * {@link #DEEP_OFFSET} posts skipped) the page's ids come first from the index alone ({@code idx_articles_order})
 * and then its posts by id on the board (its partition alone), so skipping thousands of posts reads index entries only, not the posts themselves
 * (a "deferred join"; plain SQL, no dialect).
 */
@Component
class BoardListPages {

    /** From how many skipped posts the ids are read first (page 11 of a 20-row board). */
    static final int DEEP_OFFSET = 200;

    private final ArticleSummaryRepository summaries;
    private final ArticleRepository articles;
    private final BoardPostCounts counts;
    /** Asked for when needed: what a site shows first may itself read boards. */
    private final ObjectProvider<TopPosts> topPosts;

    BoardListPages(ArticleSummaryRepository summaries, ArticleRepository articles, BoardPostCounts counts,
                   ObjectProvider<TopPosts> topPosts) {
        this.topPosts = topPosts;
        this.summaries = summaries;
        this.articles = articles;
        this.counts = counts;
    }

    /** A page of the board's posts matching {@code where} (a list of one's own posts), counted; {@link BoardSearchPages} searches. */
    Page<ArticleSummary> matching(Board board, Specification<Article> where, Pageable page) {
        Specification<ArticleSummary> onBoard = (root, query, cb) -> cb.equal(root.get("board"), board);
        return summaries.findAll(onBoard.and(MatchingIds.of(Article.class, where)), page);
    }

    /** A page of the posts of one category, counted. */
    Page<ArticleSummary> category(Board board, Long categoryId, Pageable page) {
        return summaries.findByBoardAndCategoryId(board, categoryId, page);
    }

    /**
     * A page of the posts with a picture (idx_articles_photo) or in one state of the board's skin (idx_articles_state), or
     * both, of one category or all, counted. A notice among them stays; of the posts with a picture others' secret ones
     * are left out, as in a search, so the list does not tell what they hold.
     */
    Page<ArticleSummary> filtered(Board board, ArticleSearch search, Long viewerId, boolean moderator, Pageable page) {
        Specification<ArticleSummary> onBoard = (root, query, cb) -> cb.equal(root.get("board"), board);
        var found = onBoard.and(search.narrowing());
        if (search.photos() && !moderator) {
            found = found.and((root, query, cb) -> viewerId == null ? cb.isFalse(root.get("secret"))
                    : cb.or(cb.isFalse(root.get("secret")), cb.equal(root.get("author").get("id"), viewerId)));
        }
        return summaries.findAll(found, page);
    }

    /** The open posts a site shows above the board's list now ({@link TopPosts}); no query when there are none. */
    List<ArticleSummary> top(Board board) {
        var ids = topPosts.orderedStream().flatMap(source -> source.of(board).stream()).distinct().toList();
        return ids.isEmpty() ? List.of() : inOrder(ids, summaries.findOnBoard(board.getId(), ids)).stream()
                .filter(article -> !article.isSecret() && !article.isNotice()).toList();
    }

    Page<ArticleSummary> page(Board board, Pageable page) {
        var found = posts(board, page);
        if (found.isEmpty() && page.getPageNumber() > 0) {
            counts.forget(board.getId()); // past the end: the kept count may be too high
        }
        long total = counts.of(board.getId(), () -> articles.countByBoard(board));
        return new PageImpl<>(found, page, total);
    }

    private List<ArticleSummary> posts(Board board, Pageable page) {
        if (page.getOffset() < DEEP_OFFSET) {
            return summaries.findByBoard(board, page);
        }
        var ids = summaries.findPlainListIds(board, PageRequest.of(page.getPageNumber(), page.getPageSize()));
        return ids.isEmpty() ? List.of() : inOrder(ids, summaries.findOnBoard(board.getId(), ids));
    }

    /** The posts in the order of these ids; one no longer there is left out. */
    static List<ArticleSummary> inOrder(List<Long> ids, List<ArticleSummary> posts) {
        var order = new HashMap<Long, Integer>();
        for (int i = 0; i < ids.size(); i++) {
            order.put(ids.get(i), i);
        }
        return posts.stream().sorted(Comparator.comparing(article -> order.get(article.getId()))).toList();
    }
}
