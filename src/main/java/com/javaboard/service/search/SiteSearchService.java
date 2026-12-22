package com.javaboard.service.search;

import com.javaboard.service.wordfilter.WordFilter;
import com.javaboard.service.wordfilter.WordFilterList;

import com.javaboard.domain.board.Article;
import com.javaboard.dto.board.ArticleSearch;
import com.javaboard.dto.board.BoardMenu;
import com.javaboard.dto.common.PageNavigation;
import com.javaboard.dto.common.SearchWords;
import com.javaboard.service.common.RecentCache;
import org.springframework.beans.factory.annotation.Value;
import com.javaboard.dto.search.Highlight;
import com.javaboard.dto.search.SiteSearch;
import com.javaboard.dto.search.SiteSearchView;
import com.javaboard.repository.board.ArticleSearchRepository;
import com.javaboard.repository.board.ArticleTextMatch;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.board.SecretAccess;
import com.javaboard.service.board.SecretReaders;
import com.javaboard.service.board.skin.BoardSkins;
import com.javaboard.service.member.MemberDisplayNames;
import com.javaboard.service.message.BlockedMembers;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.time.Duration;

/**
 * Site search ({@code /search}): posts of every open board the visitor may read (READ, since results show the text),
 * found by title, content or comments (every word), in relevance or newest order, with result counts per board,
 * each counted up to {@link SearchCountLimit} (shown as "1000+" past it).
 * The counts per board are kept for {@code javaboard.search.count-cache} (2 minutes) for the same words, the same
 * readable boards and the same viewer (a member's own secret posts count for them only; all visitors share), so the
 * next page, another board tab or order only reads the list. The posts of a page (their ids, in order) are kept as
 * long under the same key with the tab, order and page, so a popular search asked again reads only those posts (load
 * test: words of two letters cannot use the trigram index and cost seconds each time).
 * Posts by a member the viewer blocked show no name and none of their text ({@link BlockedMembers}), like their pages.
 * Pictures, files and hidden data are never shown; the post page itself checks the permission again.
 */
@Service
public class SiteSearchService {

    public static final int PAGE_SIZE = 20;
    private static final int MAX_CACHED_COUNTS = 10_000;
    private static final List<Highlight> COVERED = List.of(new Highlight(BlockedMembers.POST, false));

    /** What the counts per board depend on. */
    private record CountKey(SearchWords words, List<Long> boards, Long viewerId, boolean staff, int limit) {
    }

    /** What the posts of one result page depend on. */
    private record PageKey(CountKey counts, Long board, boolean byRelevance, int page) {
    }

    private final BoardAccess boards;
    private final ArticleSearchRepository articles;
    private final MemberDisplayNames names;
    private final DisplayTime displayTime;
    private final SecretReaders secretReaders;
    private final SearchCountLimit countLimit;
    private final WordFilter wordFilter;
    private final BlockedMembers blockedMembers;
    private final BoardSkins skins;
    private final RecentCache<CountKey, Map<Long, Long>> countCache;
    private final RecentCache<PageKey, List<Long>> pageCache;

    public SiteSearchService(BoardAccess boards, ArticleSearchRepository articles, MemberDisplayNames names,
                             DisplayTime displayTime, SecretReaders secretReaders, SearchCountLimit countLimit, WordFilter wordFilter,
                             BlockedMembers blockedMembers, BoardSkins skins,
                             @Value("${javaboard.search.count-cache:2m}") Duration countCacheTtl) {
        this.countCache = new RecentCache<>(MAX_CACHED_COUNTS, countCacheTtl);
        this.pageCache = new RecentCache<>(MAX_CACHED_COUNTS, countCacheTtl);
        this.secretReaders = secretReaders;
        this.countLimit = countLimit;
        this.wordFilter = wordFilter;
        this.blockedMembers = blockedMembers;
        this.skins = skins;
        this.boards = boards;
        this.articles = articles;
        this.names = names;
        this.displayTime = displayTime;
    }

    @Transactional(readOnly = true)
    public SiteSearchView search(Authentication authentication, SiteSearch search, int page) {
        return search(authentication, search, page, boardId -> true);
    }

    /** {@link #search} on the readable boards {@code onBoards} accepts (the MCP connector: boards open to AI apps). */
    @Transactional(readOnly = true)
    public SiteSearchView search(Authentication authentication, SiteSearch search, int page,
                                 java.util.function.LongPredicate onBoards) {
        var readable = new LinkedHashMap<Long, BoardMenu.Item>();
        boards.readable(authentication).forEach(group -> group.boards().stream().filter(item -> onBoards.test(item.id()))
                .forEach(item -> readable.put(item.id(), item)));
        if (!search.active() || readable.isEmpty()) {
            return SiteSearchView.empty(search);
        }
        var words = search.words();
        var principal = authentication != null && authentication.getPrincipal() instanceof DatabaseUserPrincipal user ? user : null;
        // A top administrator finds everything; other administrators what their member account does.
        boolean staff = BoardAccess.topAdministrator(authentication);
        Long viewerId = principal == null || staff ? null : principal.getUserId();
        var shared = readable.values().stream().filter(BoardMenu.Item::everyPost).map(BoardMenu.Item::id).toList();
        // Posts with one of these words are never found (admin 금지어).
        var hidden = wordFilter.words(WordFilterList.SEARCH_HIDDEN);
        int limit = countLimit.get();
        var key = new CountKey(words, readable.keySet().stream().sorted().toList(), viewerId, staff, limit);
        var cached = countCache.get(key);
        Map<Long, Long> counted;
        if (cached.isPresent()) {
            counted = cached.get();
        } else {
            counted = Map.copyOf(limit > 0 ? countUpTo(key.boards(), words, viewerId, staff, shared, hidden, limit)
                    : articles.countByBoard(scope(readable.keySet(), words, viewerId, staff, shared)
                            .and(ArticleTextMatch.of(ArticleSearch.Field.ALL, words, viewerId, staff, readable.keySet(), hidden))));
            countCache.put(key, counted);
        }
        // A board counted one past the limit has "more than" the limit: shown as limit+, paged up to the limit.
        var counts = new java.util.HashMap<Long, Long>();
        counted.forEach((id, count) -> counts.put(id, limit > 0 ? Math.min(count, limit) : count));
        boolean capped = limit > 0 && counted.values().stream().anyMatch(count -> count > limit);
        var tabs = readable.values().stream().filter(item -> counts.containsKey(item.id()))
                .map(item -> new SiteSearchView.Tab(item.id(), item.name(), counts.get(item.id()),
                        counted.get(item.id()) > counts.get(item.id()))).toList();
        long total = counts.values().stream().mapToLong(Long::longValue).sum();

        var board = search.board() != null && counts.containsKey(search.board()) ? search.board() : null;
        var shown = board == null ? search.onBoard(null) : search;
        var searched = board == null ? readable.keySet() : List.of(board);
        long matching = board == null ? total : counts.get(board);
        int pages = (int) ((matching + PAGE_SIZE - 1) / PAGE_SIZE);
        int current = Math.max(1, Math.min(page, Math.max(pages, 1)));
        boolean byRelevance = search.sort() == SiteSearch.Sort.RELEVANCE;
        var found = matching == 0 ? List.<Article>of() : page(new PageKey(key, board, byRelevance, current),
                        scope(searched, words, viewerId, staff, shared), field -> ArticleTextMatch.of(field, words, viewerId, staff, searched, hidden),
                        words,
                        capped ? Long.MAX_VALUE : matching)
                .stream().filter(article -> stillShown(article, readable, viewerId, staff)).toList();

        var authors = names.authors(found.stream().map(Article::getAuthorId).toList());
        var blocked = blockedMembers.keysOf(principal == null ? null : principal.getUserId());
        var results = new ArrayList<SiteSearchView.Result>();
        for (var article : found) {
            var item = readable.get(article.getBoard().getId());
            var author = MemberDisplayNames.Author.of(authors, article.getAuthorId());
            boolean inText = SearchHighlighter.contains(article.getTitle(), words)
                    || SearchHighlighter.contains(article.getContent(), words);
            boolean covered = BlockedMembers.hides(blocked, author.key());
            // A post closed to the viewer (a 구인 post past its date) shows no part of its text.
            var snippet = covered ? COVERED : secretReaders.sees(article.getBoard(), article, viewerId, staff)
                    ? SearchHighlighter.snippet(article.getContent(), words) : List.<Highlight>of();
            // The title stays, unless it is the whole post (한줄).
            boolean coveredTitle = covered && !skins.of(article.getBoard().getSkin()).postPages();
            results.add(new SiteSearchView.Result(article.getId(), item.code(), item.name(),
                    coveredTitle ? COVERED : SearchHighlighter.parts(article.getTitle(), words),
                    coveredTitle ? List.of() : snippet,
                    covered ? BlockedMembers.NAME : author.name(), author.level(), displayTime.formatShort(article.getCreatedAt()),
                    article.getCommentCount(), !inText, author.key(),
                    viewerId != null && viewerId.equals(article.getAuthorId()), author.gone()));
        }
        return new SiteSearchView(shown, total, capped, tabs, List.copyOf(results), PageNavigation.of(current, pages));
    }

    /**
     * The posts of these boards the viewer may find with these words, wherever they are.
     */
    private Specification<Article> scope(Collection<Long> boardIds, SearchWords words, Long viewerId, boolean staff,
                                         List<Long> shared) {
        Specification<Article> onBoards = (root, query, cb) -> root.get("board").get("id").in(boardIds);
        return onBoards.and(ArticleTextMatch.visibleTo(viewerId, staff, shared))
                .and(secretReaders.searchable(words, viewerId, staff));
    }

    /**
     * Each board counted on its own, up to one past {@code limit}: PostgreSQL reads only that board's partition (and its
     * comments) and stops there.
     */
    private Map<Long, Long> countUpTo(List<Long> boardIds, SearchWords words, Long viewerId, boolean staff,
                                      List<Long> shared, Collection<String> hidden, int limit) {
        var counts = new java.util.HashMap<Long, Long>();
        for (var boardId : boardIds) {
            var onBoard = List.of(boardId);
            long count = articles.countUpTo(scope(onBoard, words, viewerId, staff, shared)
                    .and(ArticleTextMatch.of(ArticleSearch.Field.ALL, words, viewerId, staff, onBoard, hidden)), limit);
            if (count > 0) {
                counts.put(boardId, count);
            }
        }
        return counts;
    }

    /**
     * A kept page may name a post changed since: moved to a board the viewer cannot read, or made secret. Checked again
     * like the query does, so it never shows.
     */
    private static boolean stillShown(Article article, Map<Long, BoardMenu.Item> readable, Long viewerId, boolean staff) {
        var item = readable.get(article.getBoard().getId());
        if (item == null) {
            return false;
        }
        // The secret rule is SecretAccess's; a 1:1 문의 board (not everyPost) shows only one's own posts.
        boolean own = viewerId != null && article.isWrittenBy(viewerId);
        return SecretAccess.sees(article, viewerId, staff) && (staff || own || item.everyPost());
    }

    /** The posts of the page, found again only when the page is not kept; a post deleted meanwhile is left out. */
    private List<Article> page(PageKey key, Specification<Article> scope, ArticleSearchRepository.TextPlaces text,
                               SearchWords words, long matching) {
        var ids = pageCache.get(key);
        if (ids.isEmpty()) {
            int offset = (key.page() - 1) * PAGE_SIZE;
            var found = key.byRelevance() ? articles.findRelevant(scope, text, words, matching, offset, PAGE_SIZE)
                    : articles.findNewest(scope.and(text.in(ArticleSearch.Field.ALL)), offset, PAGE_SIZE);
            pageCache.put(key, found.stream().map(Article::getId).toList());
            return found;
        }
        return articles.findAllInOrder(ids.get());
    }
}
