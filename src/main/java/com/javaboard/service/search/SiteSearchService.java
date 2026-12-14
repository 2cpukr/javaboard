package com.javaboard.service.search;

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
import com.javaboard.service.board.CommentQueryService;
import com.javaboard.service.board.SecretReaders;
import com.javaboard.service.member.MemberDisplayNames;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.time.Duration;

/**
 * Site search ({@code /search}): posts of every open board the visitor may read (READ, since results show the text),
 * found by title, content or comments (every word), in relevance or newest order, with result counts per board.
 * The counts per board are kept for {@code javaboard.search.count-cache} (2 minutes) for the same words, the same
 * readable boards and the same viewer (a member's own secret posts count for them only; all visitors share), so the
 * next page, another board tab or order only reads the list.
 * Pictures, files and hidden data are never shown; the post page itself checks the permission again.
 */
@Service
public class SiteSearchService {

    public static final int PAGE_SIZE = 20;
    private static final int MAX_CACHED_COUNTS = 10_000;

    /** What the counts per board depend on. */
    private record CountKey(SearchWords words, List<Long> boards, Long viewerId, boolean staff) {
    }

    private final BoardAccess boards;
    private final ArticleSearchRepository articles;
    private final MemberDisplayNames names;
    private final CommentQueryService comments;
    private final DisplayTime displayTime;
    private final SecretReaders secretReaders;
    private final RecentCache<CountKey, Map<Long, Long>> countCache;

    public SiteSearchService(BoardAccess boards, ArticleSearchRepository articles, MemberDisplayNames names,
                             CommentQueryService comments, DisplayTime displayTime, SecretReaders secretReaders,
                             @Value("${javaboard.search.count-cache:2m}") Duration countCacheTtl) {
        this.countCache = new RecentCache<>(MAX_CACHED_COUNTS, countCacheTtl);
        this.secretReaders = secretReaders;
        this.boards = boards;
        this.articles = articles;
        this.names = names;
        this.comments = comments;
        this.displayTime = displayTime;
    }

    @Transactional(readOnly = true)
    public SiteSearchView search(Authentication authentication, SiteSearch search, int page) {
        var readable = new LinkedHashMap<Long, BoardMenu.Item>();
        boards.readable(authentication).forEach(group -> group.boards().forEach(item -> readable.put(item.id(), item)));
        if (!search.active() || readable.isEmpty()) {
            return SiteSearchView.empty(search);
        }
        var words = search.words();
        Specification<Article> onReadable = (root, query, cb) -> root.get("board").get("id").in(readable.keySet());
        var principal = authentication != null && authentication.getPrincipal() instanceof DatabaseUserPrincipal user ? user : null;
        boolean staff = principal != null && principal.getAdminUserId() != null;
        Long viewerId = principal == null || staff ? null : principal.getUserId();
        var shared = readable.values().stream().filter(BoardMenu.Item::everyPost).map(BoardMenu.Item::id).toList();
        var where = onReadable.and(ArticleTextMatch.of(ArticleSearch.Field.ALL, words, viewerId, staff, readable.keySet()))
                .and(ArticleTextMatch.visibleTo(viewerId, staff, shared));
        var key = new CountKey(words, readable.keySet().stream().sorted().toList(), viewerId, staff);
        var cached = countCache.get(key);
        Map<Long, Long> counts;
        if (cached.isPresent()) {
            counts = cached.get();
        } else {
            counts = Map.copyOf(articles.countByBoard(where));
            countCache.put(key, counts);
        }
        var tabs = readable.values().stream().filter(item -> counts.containsKey(item.id()))
                .map(item -> new SiteSearchView.Tab(item.id(), item.name(), counts.get(item.id()))).toList();
        long total = counts.values().stream().mapToLong(Long::longValue).sum();

        var board = search.board() != null && counts.containsKey(search.board()) ? search.board() : null;
        var shown = board == null ? search.onBoard(null) : search;
        if (board != null) {
            where = where.and((root, query, cb) -> cb.equal(root.get("board").get("id"), board));
        }
        long matching = board == null ? total : counts.get(board);
        int pages = (int) ((matching + PAGE_SIZE - 1) / PAGE_SIZE);
        int current = Math.max(1, Math.min(page, Math.max(pages, 1)));
        var found = matching == 0 ? List.<Article>of() : articles.find(where, words,
                search.sort() == SiteSearch.Sort.RELEVANCE, (current - 1) * PAGE_SIZE, PAGE_SIZE);

        var authors = names.authors(found.stream().map(Article::getAuthorId).toList());
        var commentCounts = comments.counts(found);
        var results = new ArrayList<SiteSearchView.Result>();
        for (var article : found) {
            var item = readable.get(article.getBoard().getId());
            var author = MemberDisplayNames.Author.of(authors, article.getAuthorId());
            boolean inText = SearchHighlighter.contains(article.getTitle(), words)
                    || SearchHighlighter.contains(article.getContent(), words);
            // A post closed to the viewer (a 구인 post past its date) shows no part of its text.
            var snippet = secretReaders.sees(article.getBoard(), article, viewerId, staff)
                    ? SearchHighlighter.snippet(article.getContent(), words) : List.<Highlight>of();
            results.add(new SiteSearchView.Result(article.getId(), item.code(), item.name(),
                    SearchHighlighter.parts(article.getTitle(), words), snippet,
                    author.name(), author.level(), displayTime.formatShort(article.getCreatedAt()),
                    commentCounts.getOrDefault(article.getId(), 0), !inText));
        }
        return new SiteSearchView(shown, total, tabs, List.copyOf(results), PageNavigation.of(current, pages));
    }
}
