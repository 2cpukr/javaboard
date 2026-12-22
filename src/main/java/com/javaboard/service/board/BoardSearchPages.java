package com.javaboard.service.board;

import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.ArticleSummary;
import com.javaboard.domain.board.Board;
import com.javaboard.service.wordfilter.WordFilterList;
import com.javaboard.dto.board.ArticleSearch;
import com.javaboard.repository.board.ArticleSummaryRepository;
import com.javaboard.repository.common.MatchingIds;
import com.javaboard.service.board.comment.CommentDeletingEvent;
import com.javaboard.service.board.comment.CommentTextChangedEvent;
import com.javaboard.service.board.comment.CommentWrittenEvent;
import com.javaboard.service.common.RecentCache;
import com.javaboard.service.wordfilter.WordFilter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Duration;
import java.util.Collection;
import java.util.List;
import java.util.Set;

/**
 * The pages of a search on one board. How many posts match and which posts a page has (their ids, in order) are kept
 * for {@code javaboard.search.count-cache} (2 minutes, as the site search keeps its own) for the same words, page size
 * and viewer (a member's own secret posts and comments match for them only; visitors share, moderators share), so the
 * next page is not counted again and a page asked again reads only its posts. Any change to the board's posts or
 * comments on this server forgets what was kept of the board, so a new post is found at once; the time limit is for
 * changes made elsewhere (another server, a nickname, a post closed by its date).
 */
@Component
class BoardSearchPages {

    private static final int MAX_KEPT = 10_000;

    /** What the matches depend on; {@code hidden} are the search-hidden words left out. */
    private record Key(Long board, ArticleSearch search, Long viewerId, boolean moderator, Set<String> hidden) {
    }

    /** What one page depends on. */
    private record PageKey(Key matches, int size, int page) {
    }

    private final ArticleSummaryRepository summaries;
    private final WordFilter wordFilter;
    private final RecentCache<Key, Long> totals;
    private final RecentCache<PageKey, List<Long>> pages;
    /** Goes up with every change, so a page read before one is not kept after it. */
    private long generation;

    BoardSearchPages(ArticleSummaryRepository summaries, WordFilter wordFilter,
                     @Value("${javaboard.search.count-cache:2m}") Duration timeToLive) {
        this.summaries = summaries;
        this.wordFilter = wordFilter;
        this.totals = new RecentCache<>(MAX_KEPT, timeToLive);
        this.pages = new RecentCache<>(MAX_KEPT, timeToLive);
    }

    /** The search-hidden words (admin 금지어, {@link WordFilterList#SEARCH_HIDDEN}): a search finds no post with one. */
    Collection<String> hiddenWords() {
        return wordFilter.words(WordFilterList.SEARCH_HIDDEN);
    }

    /**
     * A page of the posts {@code where} finds for this search and viewer on the board, counted. It leaves out the
     * posts with one of the {@link #hiddenWords}.
     */
    Page<ArticleSummary> page(Board board, ArticleSearch search, Long viewerId, boolean moderator,
                              Specification<Article> where, Pageable page) {
        var hidden = hiddenWords();
        var key = new Key(board.getId(), search, moderator ? null : viewerId, moderator, Set.copyOf(hidden));
        var pageKey = new PageKey(key, page.getPageSize(), page.getPageNumber());
        long readAt = generation();
        var total = totals.get(key);
        if (total.isPresent() && page.getOffset() >= total.get()) {
            return new PageImpl<>(List.of(), page, total.get());
        }
        var ids = pages.get(pageKey);
        if (total.isPresent() && ids.isPresent()) {
            // Checked again: a post made secret on another server since is not shown.
            var kept = BoardListPages.inOrder(ids.get(), summaries.findOnBoard(board.getId(), ids.get())).stream()
                    .filter(post -> SecretAccess.sees(post.isSecret(), post.getAuthorId(), viewerId, moderator)).toList();
            return new PageImpl<>(kept, page, total.get());
        }
        Specification<ArticleSummary> onBoard = (root, query, cb) -> cb.equal(root.get("board"), board);
        var matches = onBoard.and(MatchingIds.of(Article.class, where));
        Page<ArticleSummary> found = total.<Page<ArticleSummary>>map(count -> new PageImpl<>(
                        summaries.findBy(matches, posts -> posts.sortBy(page.getSort()).slice(page)).getContent(), page, count))
                .orElseGet(() -> summaries.findAll(matches, page));
        keep(key, pageKey, found, readAt);
        return found;
    }

    private synchronized long generation() {
        return generation;
    }

    private synchronized void keep(Key key, PageKey pageKey, Page<ArticleSummary> found, long readAt) {
        if (readAt == generation) {
            totals.put(key, found.getTotalElements());
            pages.put(pageKey, found.getContent().stream().map(ArticleSummary::getId).toList());
        }
    }

    /** Forgets what was kept of the board's searches. */
    private synchronized void forget(Long boardId) {
        generation++;
        totals.removeIf(key -> key.board().equals(boardId));
        pages.removeIf(key -> key.matches().board().equals(boardId));
    }

    @TransactionalEventListener(fallbackExecution = true)
    public void onArticleSaved(ArticleSavedEvent event) {
        forget(event.board().getId());
    }

    @TransactionalEventListener(fallbackExecution = true)
    public void onArticleDeleting(ArticleDeletingEvent event) {
        forget(event.boardId());
    }

    @TransactionalEventListener(fallbackExecution = true)
    public void onArticleCopied(ArticleCopiedEvent event) {
        forget(event.target().getId());
        forget(event.sourceBoardId());
    }

    @TransactionalEventListener(fallbackExecution = true)
    public void onArticleFlagsChanged(ArticleFlagsChangedEvent event) {
        forget(event.boardId());
    }

    @TransactionalEventListener(fallbackExecution = true)
    public void onBoardUpdated(BoardUpdatedEvent event) {
        forget(event.boardId());
    }

    @TransactionalEventListener(fallbackExecution = true)
    public void onCommentWritten(CommentWrittenEvent event) {
        forget(event.boardId());
    }

    @TransactionalEventListener(fallbackExecution = true)
    public void onCommentTextChanged(CommentTextChangedEvent event) {
        forget(event.boardId());
    }

    @TransactionalEventListener(fallbackExecution = true)
    public void onCommentDeleting(CommentDeletingEvent event) {
        forget(event.boardId());
    }
}
