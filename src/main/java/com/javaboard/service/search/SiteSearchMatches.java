package com.javaboard.service.search;

import com.javaboard.dto.board.ArticleSearch;
import com.javaboard.dto.common.SearchWords;
import com.javaboard.repository.board.ArticleSearchRepository;
import com.javaboard.repository.board.ArticleSearchRepository.PageOrder;
import com.javaboard.repository.board.ArticleTextMatch;
import com.javaboard.repository.board.FoundPost;
import com.javaboard.repository.board.PostSearch;
import com.javaboard.service.board.BoardPostCounts;
import com.javaboard.service.board.SecretReaders;
import com.javaboard.service.common.RecentCache;
import com.javaboard.service.searchlimit.BigramSearch;
import com.javaboard.service.searchlimit.SearchCountLimit;
import com.javaboard.service.searchlimit.SearchRuns;
import com.javaboard.service.wordfilter.WordFilter;
import com.javaboard.service.wordfilter.WordFilterList;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Which posts a site search finds: how many on each board, each counted up to {@link SearchCountLimit}, and
 * one page of them. Both are kept for {@code javaboard.search.count-cache} (2 minutes) for the same words, the same
 * readable boards and the same viewer (a member's own secret posts count for them only; all visitors share), so the next
 * page, another board tab or order only looks for its posts, and a popular search asked again for none. What is not
 * kept is searched in turn ({@link SearchRuns}), outside any transaction.
 */
@Component
class SiteSearchMatches {

    static final int PAGE_SIZE = 20;
    private static final int MAX_KEPT = 10_000;

    /**
     * Who searches where.
     *
     * @param boards   the readable boards, sorted
     * @param shared   those of them that list everyone's posts
     * @param viewerId {@code null} for a visitor and for {@code staff}
     * @param staff    a top administrator: finds every post
     */
    record Reader(List<Long> boards, List<Long> shared, Long viewerId, boolean staff) {
    }

    /**
     * @param counts results on each board that has any; one more than {@code limit} means more than that
     * @param limit  what was counted to, 0: everything
     * @param stoppedAt how many the site lets be looked through when there are more ({@link SearchCountLimit#max}), else 0
     * @param board  the board narrowed to, {@code null}: all of them
     * @param page   the page found, from 1
     * @param posts  its posts, in order
     */
    record Found(Map<Long, Long> counts, int limit, int stoppedAt, Long board, int page, int pages, List<FoundPost> posts) {
    }

    /** What the counts depend on. */
    private record CountKey(SearchWords words, Reader reader, Set<String> hidden, int limit) {
    }

    /** What the posts of one page depend on. */
    private record PageKey(CountKey counts, Long board, boolean byRelevance, int page) {
    }

    private final ArticleSearchRepository articles;
    private final SecretReaders secretReaders;
    private final SearchCountLimit countLimit;
    private final SearchRuns runs;
    private final WordFilter wordFilter;
    private final BigramSearch bigram;
    private final BoardPostCounts postCounts;
    private final RecentCache<CountKey, Map<Long, Long>> countCache;
    private final RecentCache<PageKey, List<FoundPost>> pageCache;

    SiteSearchMatches(ArticleSearchRepository articles, SecretReaders secretReaders, SearchCountLimit countLimit,
                      SearchRuns runs, WordFilter wordFilter, BigramSearch bigram, BoardPostCounts postCounts,
                      @Value("${javaboard.search.count-cache:2m}") Duration timeToLive) {
        this.articles = articles;
        this.secretReaders = secretReaders;
        this.countLimit = countLimit;
        this.runs = runs;
        this.wordFilter = wordFilter;
        this.bigram = bigram;
        this.postCounts = postCounts;
        this.countCache = new RecentCache<>(MAX_KEPT, timeToLive);
        this.pageCache = new RecentCache<>(MAX_KEPT, timeToLive);
    }

    /**
     * A page of these words' results: on {@code board}, or on all the reader's boards when it is {@code null} or has
     * none. Past the last page it is the last one, unless there are more results than were counted.
     *
     * @throws com.javaboard.exception.SearchBusyException too many searches run at once
     */
    Found find(Reader reader, SearchWords words, Long board, boolean byRelevance, int page) {
        // Posts with one of these words are never found (admin 금지어).
        var hidden = wordFilter.words(WordFilterList.SEARCH_HIDDEN);
        var key = new PageKey(new CountKey(words, reader, Set.copyOf(hidden), countLimit.get()), board, byRelevance, Math.max(1, page));
        return runs.run(key, reader.viewerId() != null || reader.staff(), () -> find(key, null), () -> find(key, search(key.counts())).orElseThrow());
    }

    private PostSearch search(CountKey key) {
        var reader = key.reader();
        return articles.narrowed(new PostSearch(ArticleSearch.Field.ALL, key.words(), bigram.minWordLength(), reader.viewerId(),
                reader.staff(), reader.boards(), ArticleTextMatch.visibleTo(reader.viewerId(), reader.staff(), reader.shared())
                .and(secretReaders.searchable(key.words(), reader.viewerId(), reader.staff())), key.hidden()));
    }

    /** The page asked for, with {@code search} for what is not kept; without one, empty when something is not kept. */
    private Optional<Found> find(PageKey asked, PostSearch search) {
        int limit = asked.counts().limit();
        int max = countLimit.max();
        while (true) {
            var countKey = new CountKey(asked.counts().words(), asked.counts().reader(), asked.counts().hidden(), limit);
            var counts = countCache.get(countKey).orElse(null);
            if (counts == null) {
                if (search == null) {
                    return Optional.empty();
                }
                counts = Map.copyOf(count(search, limit));
                countCache.put(countKey, counts);
            }
            var board = asked.board() != null && counts.containsKey(asked.board()) ? asked.board() : null;
            var searched = board == null ? counts : Map.of(board, counts.get(board));
            int most = limit;
            boolean more = limit > 0 && searched.values().stream().anyMatch(count -> count > most);
            long matching = searched.values().stream().mapToLong(count -> most > 0 ? Math.min(count, most) : count).sum();
            int pages = SearchCountLimit.pages(matching, PAGE_SIZE, max);
            int further = SearchCountLimit.enough(limit, more, asked.page(), pages, matching, max);
            if (further != limit) {
                limit = further;
                continue;
            }
            int page = Math.clamp(asked.page(), 1, Math.max(pages, 1));
            var pageKey = new PageKey(countKey, board, asked.byRelevance(), page);
            var posts = matching == 0 ? Optional.of(List.<FoundPost>of()) : pageCache.get(pageKey);
            if (posts.isEmpty()) {
                if (search == null) {
                    return Optional.empty();
                }
                posts = Optional.of(posts(board == null ? search : search.on(board), asked.byRelevance(),
                        more ? Long.MAX_VALUE : matching, (page - 1) * PAGE_SIZE));
                pageCache.put(pageKey, posts.get());
            }
            return Optional.of(new Found(counts, limit, SearchCountLimit.stoppedAt(matching, more, max), board, page, pages, posts.get()));
        }
    }

    private List<FoundPost> posts(PostSearch search, boolean byRelevance, long matching, int offset) {
        return byRelevance ? articles.relevant(search, matching, offset, PAGE_SIZE)
                : articles.page(search, PageOrder.NEWEST, matching, offset, PAGE_SIZE);
    }

    /**
     * Results per board. The posts found with a rare word are known already; a common one is counted board by board, each up to
     * one past {@code limit}: PostgreSQL reads only that board's partition (and its comments) and stops there. A board
     * with no more posts than that is counted at once with its comments.
     */
    private Map<Long, Long> count(PostSearch search, int limit) {
        if (limit <= 0 || search.found() != null) {
            return articles.countByBoard(search);
        }
        var counts = new HashMap<Long, Long>();
        for (var board : search.boardIds()) {
            boolean few = postCounts.atMost(board, limit, () -> articles.posts(board, limit));
            long count = articles.count(search.on(board), limit, few);
            if (count > 0) {
                counts.put(board, count);
            }
        }
        return counts;
    }
}
