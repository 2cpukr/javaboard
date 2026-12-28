package com.javaboard.service.board;

import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.ArticleSummary;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.ListScope;
import com.javaboard.dto.board.ArticleSearch;
import com.javaboard.repository.board.ArticleSearchRepository;
import com.javaboard.repository.board.ArticleSearchRepository.PageOrder;
import com.javaboard.repository.board.ArticleSummaryRepository;
import com.javaboard.repository.board.ArticleTextMatch;
import com.javaboard.repository.board.FoundPost;
import com.javaboard.repository.board.PostSearch;
import com.javaboard.service.board.comment.CommentDeletingEvent;
import com.javaboard.service.board.comment.CommentTextChangedEvent;
import com.javaboard.service.board.comment.CommentWrittenEvent;
import com.javaboard.service.common.RecentCache;
import com.javaboard.service.member.MemberDisplayNames;
import com.javaboard.service.searchlimit.BigramSearch;
import com.javaboard.service.searchlimit.SearchCountLimit;
import com.javaboard.service.searchlimit.SearchRuns;
import com.javaboard.service.wordfilter.WordFilter;
import com.javaboard.service.wordfilter.WordFilterList;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * The pages of a search on one board. How many posts match (counted up to {@link SearchCountLimit}) and which posts a
 * page has (their ids, in order) are kept for {@code javaboard.search.count-cache} (2 minutes, as the site search keeps
 * its own) for the same words, page size and viewer (a member's own secret posts and comments match for them only;
 * visitors share, moderators share), so the next page is not counted again and a page asked again reads only its posts.
 * Any change to the board's posts or comments on this server forgets what was kept of the board, so a new post is found
 * at once; the time limit is for changes made elsewhere (another server, a nickname, a post closed by its date). What is
 * not kept is searched in turn ({@link SearchRuns}).
 */
@Component
class BoardSearchPages {

    private static final int MAX_KEPT = 10_000;

    /** What the matches depend on; {@code hidden} are the search-hidden words left out, {@code limit} what was counted to. */
    private record Key(Long board, ArticleSearch search, Long viewerId, boolean moderator, Set<String> hidden, int limit) {

        private Key upTo(int limit) {
            return new Key(board, search, viewerId, moderator, hidden, limit);
        }
    }

    /** What one page depends on. */
    private record PageKey(Key matches, int size, int page) {
    }

    /**
     * @param total  how many posts match, at most what was counted to
     * @param capped more match than that
     * @param stoppedAt how many the site lets be looked through when there are more ({@link SearchCountLimit#max}), else 0
     * @param page   the page found, from 1
     */
    record Found(List<ArticleSummary> posts, long total, boolean capped, int stoppedAt, int page, int pages) {
    }

    /** {@link Found} with the ids of its posts. */
    private record Matched(List<Long> posts, long total, boolean capped, int stoppedAt, int page, int pages) {
    }

    private final ArticleSummaryRepository summaries;
    private final ArticleSearchRepository articles;
    private final MemberDisplayNames names;
    private final SecretReaders secretReaders;
    private final WordFilter wordFilter;
    private final SearchCountLimit countLimit;
    private final SearchRuns runs;
    private final BigramSearch bigram;
    private final RecentCache<Key, Long> totals;
    private final RecentCache<PageKey, List<Long>> pages;
    /** Goes up with every change, so a page read before one is not kept after it. */
    private long generation;

    BoardSearchPages(ArticleSummaryRepository summaries, ArticleSearchRepository articles, MemberDisplayNames names,
                     SecretReaders secretReaders, WordFilter wordFilter, SearchCountLimit countLimit, SearchRuns runs,
                     BigramSearch bigram, @Value("${javaboard.search.count-cache:2m}") Duration timeToLive) {
        this.summaries = summaries;
        this.articles = articles;
        this.names = names;
        this.secretReaders = secretReaders;
        this.wordFilter = wordFilter;
        this.countLimit = countLimit;
        this.runs = runs;
        this.bigram = bigram;
        this.totals = new RecentCache<>(MAX_KEPT, timeToLive);
        this.pages = new RecentCache<>(MAX_KEPT, timeToLive);
    }

    /**
     * A page (from 1) of the posts this search finds for the viewer. Past the last page it is the last one, unless more
     * posts match than were counted. Posts with one of the search-hidden words (admin 금지어) are never found.
     *
     * @throws com.javaboard.exception.SearchBusyException too many searches run at once
     */
    Found page(Board board, ArticleSearch search, Long viewerId, boolean moderator, int page) {
        var hidden = Set.copyOf(wordFilter.words(WordFilterList.SEARCH_HIDDEN));
        var key = new PageKey(new Key(board.getId(), search, moderator ? null : viewerId, moderator, hidden, countLimit.get()),
                board.getPageRows(), Math.max(1, page));
        long readAt = generation();
        var matched = runs.run(key, viewerId != null || moderator, () -> find(key, null, readAt),
                () -> find(key, search(board, key.matches(), viewerId), readAt).orElseThrow());
        // Checked again: a post made secret on another server since it was kept is not shown.
        var posts = matched.posts().isEmpty() ? List.<ArticleSummary>of()
                : BoardListPages.inOrder(matched.posts(), summaries.findOnBoard(board.getId(), matched.posts())).stream()
                .filter(post -> SecretAccess.sees(post.isSecret(), post.getAuthorId(), viewerId, moderator)).toList();
        return new Found(posts, matched.total(), matched.capped(), matched.stoppedAt(), matched.page(), matched.pages());
    }

    /** The page asked for, with {@code search} for what is not kept; without one, empty when something is not kept. */
    private Optional<Matched> find(PageKey asked, PostSearch search, long readAt) {
        int limit = asked.matches().limit();
        int size = asked.size();
        int max = countLimit.max();
        while (true) {
            var key = asked.matches().upTo(limit);
            var counted = totals.get(key).orElse(null);
            if (counted == null) {
                if (search == null) {
                    return Optional.empty();
                }
                counted = articles.count(search, limit);
                keep(totals, key, counted, readAt);
            }
            boolean more = limit > 0 && counted > limit;
            long total = more ? limit : counted;
            int last = SearchCountLimit.pages(total, size, max);
            int further = SearchCountLimit.enough(limit, more, asked.page(), last, total, max);
            if (further != limit) {
                limit = further;
                continue;
            }
            int page = Math.clamp(asked.page(), 1, Math.max(last, 1));
            var pageKey = new PageKey(key, size, page);
            var posts = total == 0 ? Optional.of(List.<Long>of()) : pages.get(pageKey);
            if (posts.isEmpty()) {
                if (search == null) {
                    return Optional.empty();
                }
                posts = Optional.of(articles.page(search, PageOrder.LIST, more ? Long.MAX_VALUE : total, (page - 1) * size, size)
                        .stream().map(FoundPost::id).toList());
                keep(pages, pageKey, posts.get(), readAt);
            }
            return Optional.of(new Matched(posts.get(), total, more, SearchCountLimit.stoppedAt(total, more, max), page, last));
        }
    }

    private PostSearch search(Board board, Key key, Long viewerId) {
        var search = key.search();
        boolean moderator = key.moderator();
        var shared = board.getListScope() == ListScope.ALL ? List.of(board.getId()) : List.<Long>of();
        var scope = ArticleTextMatch.visibleTo(viewerId, moderator, shared)
                .and(search.field() == ArticleSearch.Field.AUTHOR ? writtenBy(names.idOf(search.query()).orElse(null))
                        : secretReaders.searchable(search.words(), viewerId, moderator));
        if (board.getListScope().ownOnly(moderator)) {
            scope = scope.and(writtenBy(viewerId));
        }
        if (search.category() != null) {
            scope = scope.and((root, query, cb) -> cb.equal(root.get("categoryId"), search.category()));
        }
        if (search.photos()) {
            scope = scope.and((root, query, cb) -> cb.isTrue(root.get("photo")));
        }
        if (search.state() != null) {
            scope = scope.and(search.state().where());
        }
        return articles.narrowed(new PostSearch(search.field(), search.words(), bigram.minWordLength(), viewerId, moderator,
                List.of(board.getId()), scope, key.hidden()));
    }

    /** Posts of this member; none when there is no such member. */
    private static Specification<Article> writtenBy(Long userId) {
        return (root, query, cb) -> userId == null ? cb.disjunction() : cb.equal(root.get("author").get("id"), userId);
    }

    private synchronized long generation() {
        return generation;
    }

    private synchronized <K, V> void keep(RecentCache<K, V> kept, K key, V value, long readAt) {
        if (readAt == generation) {
            kept.put(key, value);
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
