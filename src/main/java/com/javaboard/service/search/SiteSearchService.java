package com.javaboard.service.search;


import com.javaboard.domain.board.ArticleSummary;
import com.javaboard.dto.board.BoardMenu;
import com.javaboard.dto.common.PageNavigation;
import com.javaboard.dto.common.SearchWords;
import com.javaboard.dto.search.Highlight;
import com.javaboard.dto.search.SiteSearch;
import com.javaboard.dto.search.SiteSearchView;
import com.javaboard.repository.board.ArticleSearchRepository;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.board.SecretAccess;
import com.javaboard.service.board.SecretReaders;
import com.javaboard.service.board.skin.BoardSkins;
import com.javaboard.service.member.MemberDisplayNames;
import com.javaboard.service.message.BlockedMembers;
import com.javaboard.service.searchlimit.SearchCountLimit;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Site search ({@code /search}): posts of every open board the visitor may read (READ, since results show the text),
 * found by title, content or comments (every word), in relevance or newest order, with result counts per board,
 * each counted up to {@link SearchCountLimit} (shown as "500+" past it). {@link SiteSearchMatches} finds them, which is
 * the heavy part and waits its turn, so nothing here is in a transaction.
 * Posts by a member the viewer blocked show no name and none of their text ({@link BlockedMembers}), like their pages.
 * Pictures, files and hidden data are never shown; the post page itself checks the permission again.
 */
@Service
public class SiteSearchService {

    public static final int PAGE_SIZE = SiteSearchMatches.PAGE_SIZE;
    private static final List<Highlight> COVERED = List.of(new Highlight(BlockedMembers.POST, false));

    private final BoardAccess boards;
    private final SiteSearchMatches matches;
    private final ArticleSearchRepository articles;
    private final MemberDisplayNames names;
    private final DisplayTime displayTime;
    private final SecretReaders secretReaders;
    private final BlockedMembers blockedMembers;
    private final BoardSkins skins;

    public SiteSearchService(BoardAccess boards, SiteSearchMatches matches, ArticleSearchRepository articles,
                             MemberDisplayNames names, DisplayTime displayTime, SecretReaders secretReaders,
                             BlockedMembers blockedMembers, BoardSkins skins) {
        this.boards = boards;
        this.matches = matches;
        this.articles = articles;
        this.names = names;
        this.displayTime = displayTime;
        this.secretReaders = secretReaders;
        this.blockedMembers = blockedMembers;
        this.skins = skins;
    }

    public SiteSearchView search(Authentication authentication, SiteSearch search, int page) {
        return search(authentication, search, page, boardId -> true);
    }

    /** {@link #search} on the readable boards {@code onBoards} accepts (the MCP connector: boards open to AI apps). */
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
        boolean byRelevance = search.sort() == SiteSearch.Sort.RELEVANCE;
        var matched = matches.find(new SiteSearchMatches.Reader(readable.keySet().stream().sorted().toList(), shared, viewerId, staff),
                words, search.board(), byRelevance, page);
        // A board counted one past the limit has "more than" the limit: shown as limit+.
        int limit = matched.limit();
        var tabs = readable.values().stream().filter(item -> matched.counts().containsKey(item.id())).map(item -> {
            long count = matched.counts().get(item.id());
            boolean more = limit > 0 && count > limit;
            return new SiteSearchView.Tab(item.id(), item.name(), more ? limit : count, more);
        }).toList();
        long total = tabs.stream().mapToLong(SiteSearchView.Tab::count).sum();
        boolean capped = tabs.stream().anyMatch(SiteSearchView.Tab::capped);
        var shown = search.onBoard(matched.board());
        var found = articles.read(matched.posts()).stream()
                .filter(kept -> stillShown(kept.post(), readable, viewerId, staff)).toList();

        var authors = names.authors(found.stream().map(kept -> kept.post().getAuthorId()).toList());
        var blocked = blockedMembers.keysOf(principal == null ? null : principal.getUserId());
        var results = new ArrayList<SiteSearchView.Result>();
        for (var kept : found) {
            var article = kept.post();
            var item = readable.get(article.getBoard().getId());
            var author = MemberDisplayNames.Author.of(authors, article.getAuthorId());
            boolean inContent = SearchHighlighter.contains(kept.text(), words);
            boolean inText = inContent || SearchHighlighter.contains(article.getTitle(), words);
            boolean covered = BlockedMembers.hides(blocked, author.key());
            // A post closed to the viewer (a 구인 post past its date) shows no part of its text.
            var snippet = covered ? COVERED : secretReaders.sees(article.getBoard(), article, viewerId, staff)
                    ? snippet(kept.text(), words, inContent) : List.<Highlight>of();
            // The title stays, unless it is the whole post (한줄).
            boolean coveredTitle = covered && !skins.of(article.getBoard().getSkin()).postPages();
            results.add(new SiteSearchView.Result(article.getId(), item.code(), item.name(),
                    coveredTitle ? COVERED : SearchHighlighter.parts(article.getTitle(), words),
                    coveredTitle ? List.of() : snippet,
                    covered ? BlockedMembers.NAME : author.name(), author.level(), displayTime.formatShort(article.getCreatedAt()),
                    article.getCommentCount(), !inText, author.key(),
                    viewerId != null && viewerId.equals(article.getAuthorId()), author.gone(), article.isSecret()));
        }
        return new SiteSearchView(shown, total, capped, matched.stoppedAt(), tabs, List.copyOf(results), PageNavigation.of(matched.page(), matched.pages()));
    }

    private static List<Highlight> snippet(String text, SearchWords words, boolean found) {
        return found ? SearchHighlighter.snippet(text, words) : SearchHighlighter.beginning(text);
    }

    /**
     * A kept page may name a post changed since, e.g. made secret, or on a board the viewer can no longer read. Checked
     * again like the query does, so it never shows.
     */
    private static boolean stillShown(ArticleSummary article, Map<Long, BoardMenu.Item> readable, Long viewerId, boolean staff) {
        var item = readable.get(article.getBoard().getId());
        if (item == null) {
            return false;
        }
        // The secret rule is SecretAccess's; a 1:1 문의 board (not everyPost) shows only one's own posts.
        boolean own = viewerId != null && article.isWrittenBy(viewerId);
        return SecretAccess.sees(article.isSecret(), article.getAuthorId(), viewerId, staff) && (staff || own || item.everyPost());
    }
}
